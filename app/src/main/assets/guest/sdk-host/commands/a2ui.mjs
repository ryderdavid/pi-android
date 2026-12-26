/**
 * A2UI 表面的三条薄命令（openspec/changes/add-a2ui-chat-surfaces，D5 / D7 / D11）。
 *
 *   a2ui.action   用户在表面上的一次操作 → 官方 `AgentSession.sendCustomMessage`
 *                 （customType "a2ui.action"，display: true）。这条 custom_message 条目本身就是回执：
 *                 进会话 JSONL、随 /tree 分支、所有配对客户端都看得到。
 *   a2ui.error    表面画不出来 → 同一个 sendCustomMessage（customType "a2ui.error"，display: false，
 *                 deliverAs "followUp"），让模型看到哪里错了并重发。
 *   a2ui.call     agent function（D11）：发到宿主事件总线 `a2ui:call`，等扩展在 `a2ui:result` 上用同一个
 *                 callId 回答；`a2ui.cancel` 发 `a2ui:cancel`。不开新一轮、不写会话。
 *
 * 投递规则全部是 SDK 自己的（agent-session.d.ts:665）：空闲时 triggerTurn 开一轮；流式中按
 * deliverAs 排队（默认 followUp，组件在目录里声明 steer 时用 steer）。宿主不自造队列、不改写内容。
 */
import { randomUUID } from "node:crypto";
import { ERR, HostError, bad, optStr, str } from "../protocol.mjs";
import { DEFERRED } from "./registry.mjs";
import { withState } from "../state.mjs";

export const A2UI_LIMITS = Object.freeze({
  name: 128,
  id: 256,
  userMessage: 2048,
  summary: 160,
  contextBytes: 16 * 1024,
  errorBytes: 12 * 1024,
  callArgsBytes: 4 * 1024,
  resultBytes: 256 * 1024,
  callTimeoutMs: 60_000,
});

const bytes = (value) => Buffer.byteLength(JSON.stringify(value ?? null), "utf8");
const isObject = (v) => v !== null && typeof v === "object" && !Array.isArray(v);

function boundedStr(args, key, max, required = true) {
  const value = required ? str(args, key) : optStr(args, key);
  if (value !== undefined && value.length > max) throw bad(`${key} 超过 ${max} 个字符`);
  return value;
}

/** 校验并整理一条 a2ui.action 参数；只保留组件声明过的字段，绝不带整个数据模型（sendDataModel 关闭）。 */
export function actionPayload(args) {
  const name = boundedStr(args, "name", A2UI_LIMITS.name);
  const surfaceId = boundedStr(args, "surfaceId", A2UI_LIMITS.id);
  const sourceComponentId = boundedStr(args, "sourceComponentId", A2UI_LIMITS.id);
  const context = args.context ?? {};
  if (!isObject(context)) throw bad("context 必须是对象");
  if (bytes(context) > A2UI_LIMITS.contextBytes) throw bad(`context 超过 ${A2UI_LIMITS.contextBytes / 1024} KiB`);
  const userMessage = boundedStr(args, "userMessage", A2UI_LIMITS.userMessage, false);
  const summary = boundedStr(args, "summary", A2UI_LIMITS.summary, false) ?? name;
  const supersedes = boundedStr(args, "supersedes", A2UI_LIMITS.id, false);
  const timestamp = boundedStr(args, "timestamp", 64, false) ?? new Date().toISOString();
  if (args.steer !== undefined && typeof args.steer !== "boolean") throw bad("steer 必须是布尔值");
  const action = { name, surfaceId, sourceComponentId, timestamp, context, ...(userMessage ? { userMessage } : {}) };
  const id = randomUUID();
  const lines = [`A2UI action: ${JSON.stringify({ version: "1.0", action })}`];
  if (supersedes) lines.push(`This replaces the owner's earlier answer (${supersedes}) on surface "${surfaceId}"; act on this one instead.`);
  return {
    message: {
      customType: "a2ui.action",
      content: lines.join("\n"),
      display: true,
      details: { id, ...action, summary, ...(supersedes ? { supersedes } : {}) },
    },
    id,
    steer: args.steer === true,
  };
}

/** 校验 a2ui.error 参数，组织成给模型看的修复提示。 */
export function errorPayload(args) {
  const surfaceId = args.surfaceId == null ? null : boundedStr(args, "surfaceId", A2UI_LIMITS.id);
  const fence = boundedStr(args, "fence", A2UI_LIMITS.id, false) ?? null;
  const attempt = Number.isInteger(args.attempt) && args.attempt > 0 ? args.attempt : 1;
  const errors = Array.isArray(args.errors) ? args.errors.filter((e) => typeof e === "string").slice(0, 8).map((e) => e.slice(0, 400)) : [];
  if (!errors.length) throw bad("errors 必须是非空字符串数组");
  const source = typeof args.source === "string" ? args.source : "";
  if (Buffer.byteLength(source, "utf8") > A2UI_LIMITS.errorBytes) throw bad(`source 超过 ${A2UI_LIMITS.errorBytes / 1024} KiB`);
  const content = [
    `A2UI error: the app could not draw ${surfaceId ? `surface "${surfaceId}"` : "an a2ui fence"} (repair attempt ${attempt} of 2).`,
    ...errors.map((e) => `- ${e}`),
    "Resend the whole surface as a corrected a2ui fence (createSurface with the same surfaceId, then its components). Use only components from the basic catalog and pi.chat/v1.",
  ].join("\n");
  return {
    customType: "a2ui.error",
    content,
    display: false,
    details: { surfaceId, fence, attempt, errors, source },
  };
}

export function register(reg, { controller }) {
  /** callId → { reply, timer } */
  const pending = new Map();

  /** 空闲时 sendCustomMessage(triggerTurn) 要等整轮结束才 resolve：预检过了就先应答（同 chat.send）。 */
  function deliver(s, message, options, reply, data) {
    const streaming = s.isStreaming;
    const opts = streaming ? { deliverAs: options.deliverAs } : { triggerTurn: true };
    const delivery = streaming ? options.deliverAs : "turn";
    const ack = () => {
      if (reply.settled) return;
      let payload;
      try {
        payload = withState(controller, { ...data, delivery });
      } catch {
        payload = { ...data, delivery };
      }
      reply.ok(payload);
    };
    Promise.resolve(streaming ? undefined : controller.ensureHttpSettings?.())
      .then(() => {
        const run = s.sendCustomMessage(message, opts);
        // 流式中只是入队，立刻 resolve；空闲时 resolve 在整轮之后，所以下一个宏任务就应答。
        if (!streaming) setTimeout(ack, 0);
        return run;
      })
      .then(ack)
      .catch((error) => {
        const msg = String(error?.message ?? error);
        if (!reply.settled) reply.fail(new HostError(ERR.REJECTED, msg));
        else controller.hub.emit("agent.error", { message: msg });
      });
  }

  reg.add("a2ui.action", (args, call) => {
    const s = controller.requireSession();
    const { message, id, steer } = actionPayload(args);
    const reply = call.defer();
    deliver(s, message, { deliverAs: steer ? "steer" : "followUp" }, reply, { id });
    return DEFERRED;
  });

  reg.add("a2ui.error", (args, call) => {
    const s = controller.requireSession();
    const message = errorPayload(args);
    const reply = call.defer();
    deliver(s, message, { deliverAs: "followUp" }, reply, {});
    return DEFERRED;
  });

  reg.add("a2ui.call", (args, call) => {
    controller.requireSession();
    const bus = controller.bus;
    if (!bus) throw new HostError(ERR.UNSUPPORTED, "事件总线尚未就绪");
    const surfaceId = boundedStr(args, "surfaceId", A2UI_LIMITS.id);
    const callId = boundedStr(args, "callId", A2UI_LIMITS.id);
    const name = boundedStr(args, "name", A2UI_LIMITS.name);
    const callArgs = args.args ?? {};
    if (!isObject(callArgs)) throw bad("args 必须是对象");
    if (bytes(callArgs) > A2UI_LIMITS.callArgsBytes) throw bad(`args 超过 ${A2UI_LIMITS.callArgsBytes / 1024} KiB`);
    if (pending.has(callId)) throw new HostError(ERR.BUSY, `callId 重复：${callId}`);
    const reply = call.defer();
    const timer = setTimeout(() => {
      if (!pending.delete(callId)) return;
      bus.emit("a2ui:cancel", { callId });
      reply.fail(new HostError(ERR.REJECTED, "timeout"));
    }, A2UI_LIMITS.callTimeoutMs);
    timer.unref?.();
    pending.set(callId, { reply, timer });
    // 扩展的 a2ui:call 处理器若认领这个函数名，就同步把 claimed 置真；没人认领 = 未注册，立刻拒绝，不跑任何处理器。
    const request = { surfaceId, callId, name, args: callArgs, claimed: false };
    try {
      bus.emit("a2ui:call", request);
    } catch (error) {
      settle(callId, { error: String(error?.message ?? error) });
      return DEFERRED;
    }
    if (!request.claimed) settle(callId, { error: `function not registered: ${name}`, code: ERR.NOT_FOUND });
    return DEFERRED;
  });

  reg.add("a2ui.cancel", (args) => {
    const callId = boundedStr(args, "callId", A2UI_LIMITS.id);
    const was = pending.has(callId);
    if (was) {
      controller.bus?.emit("a2ui:cancel", { callId });
      settle(callId, { error: "cancelled" });
    }
    return { cancelled: was };
  });

  function settle(callId, result) {
    const entry = pending.get(callId);
    if (!entry) return false;
    pending.delete(callId);
    clearTimeout(entry.timer);
    if (result.error !== undefined) {
      entry.reply.fail(new HostError(result.code ?? ERR.REJECTED, String(result.error)));
      return true;
    }
    if (bytes(result.value) > A2UI_LIMITS.resultBytes) {
      entry.reply.fail(new HostError(ERR.REJECTED, "result too large"));
      return true;
    }
    entry.reply.ok({ version: "1.0", agentFunctionResponse: { functionCallId: callId, value: result.value ?? null } });
    return true;
  }

  // 总线在 session.open 时才建；结果监听挂在 controller 上一次（换会话 / reload 不重建总线）。
  controller.onA2uiBus = (bus) => {
    bus.on("a2ui:result", (data) => {
      if (!isObject(data) || typeof data.callId !== "string") return;
      settle(data.callId, data.error !== undefined ? { error: data.error } : { value: data.value });
    });
    // 扩展请求会话持续列入「需要关注」，直到它自己释放（openspec add-sign-off-card D3）。只转发校验、截短后的字段。
    const holdId = (data) => (isObject(data) && typeof data.id === "string" && /^[\w.:-]{1,64}$/.test(data.id) ? data.id : null);
    bus.on("attention:hold", (data) => {
      const id = holdId(data);
      if (!id) return;
      const count = Number.isInteger(data.count) && data.count > 0 ? Math.min(data.count, 99) : null;
      controller.hub.emit("attention.hold", { id, count, text: String(data.text ?? "").replace(/\s+/g, " ").trim().slice(0, 240) });
    });
    bus.on("attention:release", (data) => {
      const id = holdId(data);
      if (id) controller.hub.emit("attention.release", { id });
    });
    // 扩展同步询问：这个客户端能画哪些卡片（D6）。
    bus.on("signoff:client", (data) => {
      if (typeof data?.reply === "function") data.reply({ cards: ["SignOff"] });
    });
    // 助理扩展包的三张卡片（openspec draw-assistant-packages D2 / D5 / D8）。
    for (const [channel, card] of [["space:client", "Space"], ["outbox:client", "HandOver"], ["routine:client", "Watching"]]) {
      bus.on(channel, (data) => {
        if (typeof data?.reply === "function") data.reply({ cards: [card] });
      });
    }
  };
}
