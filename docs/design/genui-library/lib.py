# Shared pieces for the Pi generative-UI library build: icons, tokens, CSS, mock helpers.
import html, json, os, re

HERE = os.path.dirname(os.path.abspath(__file__))
_CHAT_CSS = os.path.join(HERE, '..', 'chat-mode', 'pi.css')
PI_CSS = open(_CHAT_CSS).read() if os.path.exists(_CHAT_CSS) else open(os.path.join(HERE, 'pi.css')).read()

ICONS = {
 'table':'M3 5h18v14H3zM3 10h18M3 15h18M9 5v14','list':'M9 6h12M9 12h12M9 18h12M3 6l1.5 1.5L7 5M3 12l1.5 1.5L7 11M3 18l1.5 1.5L7 17',
 'slider':'M4 6h10M18 6h2M4 12h2M10 12h10M4 18h8M16 18h4M14 4v4M6 10v4M12 16v4','chart':'M4 20V4M4 20h16M9 20v-7M14 20V8M19 20v-11',
 'flow':'M4 4h7v5H4zM13 15h7v5h-7zM7.5 9v5.5a3 3 0 0 0 3 3H13','frame':'M3 5h18v14H3zM3 9h18M8 9v10','code':'M8 7l-5 5 5 5M16 7l5 5-5 5',
 'search':'M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM20 20l-4-4','alert':'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 8v5M12 16v.5',
 'ccheck':'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM8 12l3 3 5-6','cdot':'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 9.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z',
 'circle':'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z','down':'M6 9l6 6 6-6','up':'M6 15l6-6 6 6','right':'M9 6l6 6-6 6','left':'M15 6l-6 6 6 6',
 'max':'M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7','more':'M5 12h.01M12 12h.01M19 12h.01','msg':'M4 5h16v11H9l-5 4z','branch':'M6 4v12M6 16a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM18 4a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM18 8c0 5-12 3-12 8',
 'book':'M4 5a2 2 0 0 1 2-2h14v16H6a2 2 0 0 0-2 2zM4 21V5','plus':'M12 5v14M5 12h14','minus':'M5 12h14','x':'M6 6l12 12M18 6L6 18','check':'M5 12l5 5 9-10',
 'clock':'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 7v5l3 2','cal':'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4','pin':'M12 21s7-6.2 7-11a7 7 0 1 0-14 0c0 4.8 7 11 7 11zM12 8a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z',
 'user':'M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM4 20a8 8 0 0 1 16 0','users':'M9 5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zM2 20a7 7 0 0 1 14 0M16 5.5a3.5 3.5 0 0 1 0 6.5M18 14.5a7 7 0 0 1 4 5.5',
 'mail':'M3 6h18v12H3zM3 7l9 6 9-6','send':'M4 12l16-8-6 16-3-7z','edit':'M4 20h4L19 9l-4-4L4 16zM13 7l4 4','trash':'M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5',
 'star':'M12 3.5l2.6 5.4 5.9.8-4.3 4.1 1 5.9-5.2-2.8-5.2 2.8 1-5.9L3.5 9.7l5.9-.8z','bolt':'M13 3L5 13h6l-1 8 8-10h-6z','sun':'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4',
 'moon':'M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z','cloud':'M7 18a4.5 4.5 0 0 1-.5-9A6 6 0 0 1 18 10.5a3.8 3.8 0 0 1 0 7.5z','rain':'M7 15a4.5 4.5 0 0 1-.5-9A6 6 0 0 1 18 7.5a3.8 3.8 0 0 1 0 7.5M8 18v3M12 17v3M16 18v3',
 'home':'M4 11l8-7 8 7v9H4zM10 20v-6h4v6','bulb':'M9 18h6M10 21h4M12 3a6 6 0 0 0-4 10.5c.7.7 1 1.5 1 2.5h6c0-1 .3-1.8 1-2.5A6 6 0 0 0 12 3z','thermo':'M10 4a2 2 0 1 1 4 0v9.5a4 4 0 1 1-4 0zM12 9v8',
 'play':'M7 4l13 8-13 8z','pause':'M7 4v16M17 4v16','stop':'M6 6h12v12H6z','next':'M5 4l10 8-10 8zM19 5v14','prev':'M19 4L9 12l10 8zM5 5v14','music':'M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z',
 'bell':'M6 16V11a6 6 0 1 1 12 0v5l2 2H4zM10 21h4','box':'M3 8l9-5 9 5v8l-9 5-9-5zM3 8l9 5 9-5M12 13v8','truck':'M2 6h11v10H2zM13 9h4l4 4v3h-8zM6 16a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM17 16a2 2 0 1 0 0 4 2 2 0 0 0 0-4z',
 'plane':'M10 13L3 11l1-2 7 1 4-5c1-1.2 3-1 3 .5L16 10l2 9-2 1-4-7-3 3v3l-2 1-1-4-4-1 1-2h3z','ccard':'M3 6h18v12H3zM3 10h18M7 15h4','lock':'M6 11h12v9H6zM8 11V8a4 4 0 1 1 8 0v3','shield':'M12 3l8 3v6c0 4.5-3.2 8-8 9-4.8-1-8-4.5-8-9V6z',
 'file':'M6 3h8l4 4v14H6zM14 3v4h4','folder':'M3 6h6l2 2h10v11H3z','image':'M3 5h18v14H3zM3 16l5-5 4 4 3-3 6 5M8.5 8.5h.01','link':'M10 14a4 4 0 0 0 6 0l3-3a4 4 0 0 0-6-6l-1 1M14 10a4 4 0 0 0-6 0l-3 3a4 4 0 0 0 6 6l1-1',
 'globe':'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18','mic':'M12 3a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3zM5 11a7 7 0 0 0 14 0M12 18v3','undo':'M9 7L4 12l5 5M4 12h10a6 6 0 0 1 0 12',
 'grip':'M9 6h.01M15 6h.01M9 12h.01M15 12h.01M9 18h.01M15 18h.01','filter':'M3 5h18l-7 8v6l-4 1v-7z','sort':'M7 4v16M7 20l-3-3M7 20l3-3M17 20V4M17 4l-3 3M17 4l3 3','eye':'M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z',
 'bot':'M5 8h14v11H5zM12 4v4M9 13v1.5M15 13v1.5M2 13v3M22 13v3','spark':'M12 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2zM19 3v4M17 5h4','target':'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 12h.01','flag':'M5 21V4M5 4h12l-2 4 2 4H5',
 'layers':'M12 3l9 5-9 5-9-5zM3 13l9 5 9-5M3 17l9 5 9-5','map':'M9 4L3 6v14l6-2 6 2 6-2V4l-6 2zM9 4v14M15 6v14','phone':'M6 3h4l2 5-2.5 1.5a11 11 0 0 0 5 5L16 12l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 4 5a2 2 0 0 1 2-2z',
 'term':'M3 5h18v14H3zM7 9l3 3-3 3M12 15h5','pr':'M6 4a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM6 8v8M6 16a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM18 16a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM18 16V9a3 3 0 0 0-3-3h-3M14 3l-3 3 3 3',
 'flask':'M9 3h6M10 3v6L4.5 19a1.5 1.5 0 0 0 1.3 2h12.4a1.5 1.5 0 0 0 1.3-2L14 9V3M7 15h10','refresh':'M4 12a8 8 0 0 1 14-5l2 2M20 4v5h-5M20 12a8 8 0 0 1-14 5l-2-2M4 20v-5h5',
 'download':'M12 4v11M7 11l5 5 5-5M4 20h16','upload':'M12 16V5M7 9l5-5 5 5M4 20h16','tag':'M3 12V4h8l10 10-8 8zM7.5 8h.01','quote':'M5 17c3 0 4-2 4-5V7H4v5h3M15 17c3 0 4-2 4-5V7h-5v5h3',
 'scale':'M12 4v16M6 20h12M5 7h14M5 7l-3 7a3 3 0 0 0 6 0zM19 7l-3 7a3 3 0 0 0 6 0z','battery':'M3 8h15v8H3zM21 11v2M6 11v2M9 11v2M12 11v2','plug':'M9 3v5M15 3v5M6 8h12v3a6 6 0 0 1-12 0zM12 17v4',
 'drop':'M12 3s6 6.5 6 11a6 6 0 0 1-12 0c0-4.5 6-11 6-11z','wind':'M3 9h11a3 3 0 1 0-3-3M3 14h15a3 3 0 1 1-3 3M3 19h7','gear':'M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM12 2v3M12 19v3M4.2 6l2.6 1.5M17.2 16.5l2.6 1.5M4.2 18l2.6-1.5M17.2 7.5L19.8 6',
 'key':'M14.5 4a5.5 5.5 0 1 0 0 11 5.5 5.5 0 0 0 0-11zM10.5 13.5L3 21M6 18l2 2M16 8.5h.01','info':'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v6M12 7.5v.5','heart':'M12 20s-8-5-8-11a4.5 4.5 0 0 1 8-2.5A4.5 4.5 0 0 1 20 9c0 6-8 11-8 11z',
 'tup':'M7 11v9H4v-9zM7 11l4-8a2.5 2.5 0 0 1 2.5 3L13 9h5.5a2 2 0 0 1 2 2.4l-1.3 7a2 2 0 0 1-2 1.6H7','tdown':'M7 13V4H4v9zM7 13l4 8a2.5 2.5 0 0 0 2.5-3L13 15h5.5a2 2 0 0 0 2-2.4l-1.3-7a2 2 0 0 0-2-1.6H7',
 'copy':'M9 9h11v11H9zM5 15H4V4h11v1','clip':'M20 11l-8 8a5 5 0 0 1-7-7l8.5-8.5a3.5 3.5 0 0 1 5 5L10 17a2 2 0 0 1-3-3l7.5-7.5','grid':'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z',
 'tree':'M5 4v13h6M5 9h6M11 7h8v4h-8zM11 15h8v4h-8z','ext':'M14 4h6v6M20 4l-9 9M18 14v6H4V6h6','side':'M3 5h18v14H3zM15 5v14','menu':'M4 7h16M4 12h10','at':'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM16 12v1.5a2.5 2.5 0 0 0 5 0V12a9 9 0 1 0-4 7.5',
 'slash':'M15 4L9 20','arrowup':'M12 19V5M6 11l6-6 6 6','palette':'M12 3a9 9 0 1 0 0 18c1.5 0 2-1 2-2s-.5-1.5-.5-2.5S14 15 15 15h2a4 4 0 0 0 4-4c0-4.5-4-8-9-8zM7.5 11h.01M10 7.5h.01M14.5 7.5h.01',
 'camera':'M3 8h4l2-3h6l2 3h4v11H3zM12 10.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7z','repeat':'M17 3l3 3-3 3M4 11V9a3 3 0 0 1 3-3h13M7 21l-3-3 3-3M20 13v2a3 3 0 0 1-3 3H4','hour':'M7 3h10M7 21h10M7 3c0 5 5 5 5 9s-5 4-5 9M17 3c0 5-5 5-5 9s5 4 5 9',
 'cart':'M3 4h3l2.5 11h10L21 7H7M9 19.5h.01M17.5 19.5h.01','news':'M4 5h13v14H6a2 2 0 0 1-2-2zM17 9h3v8a2 2 0 0 1-2 2M8 9h5M8 13h5M8 16h3','brain':'M9 4a3 3 0 0 0-3 3 3 3 0 0 0-2 5 3 3 0 0 0 2 5 3 3 0 0 0 6 0V7a3 3 0 0 0-3-3zM15 4a3 3 0 0 1 3 3 3 3 0 0 1 2 5 3 3 0 0 1-2 5 3 3 0 0 1-6 0',
 'game':'M7 8h10a5 5 0 0 1 5 5v1a3 3 0 0 1-5.5 1.5L15 14H9l-1.5 1.5A3 3 0 0 1 2 14v-1a5 5 0 0 1 5-5zM7 11v3M5.5 12.5h3M16 12h.01M18 13.5h.01','slides':'M3 4h18v12H3zM8 21l4-5 4 5M12 16v0',
 'cube':'M12 3l8 4.5v9L12 21l-8-4.5v-9zM4 7.5l8 4.5 8-4.5M12 12v9','swap':'M7 4L3 8l4 4M3 8h14M17 12l4 4-4 4M21 16H7','note':'M5 3h14v12l-6 6H5zM13 21v-6h6M8 8h8M8 12h5','wifi':'M2 9a15 15 0 0 1 20 0M5.5 12.5a10 10 0 0 1 13 0M9 16a5 5 0 0 1 6 0M12 19.5h.01',
}

def I(name, cls='s', style=''):
    d = ICONS.get(name)
    assert d, 'icon ' + name
    st = f' style="{style}"' if style else ''
    return f'<svg class="ic {cls}" viewBox="0 0 24 24" aria-hidden="true"{st}><path d="{d}"></path></svg>'

def esc(s): return html.escape(s, quote=True)

def ctx(d):
    return esc(json.dumps(d, separators=(',', ':')))

def btn(label, kind='', act=None, c=None, icon=None, cls='', extra=''):
    a = f' data-act="{act}"' if act else ''
    if c is not None: a += f' data-ctx="{ctx(c)}"'
    ic = I(icon, 'xs') if icon else ''
    return f'<button class="btn {kind} {cls}"{a} {extra}>{ic}{label}</button>'

def ib(icon, label, act=None, c=None, cls='', extra=''):
    a = f' data-act="{act}"' if act else ''
    if c is not None: a += f' data-ctx="{ctx(c)}"'
    return f'<button class="ib {cls}" aria-label="{label}"{a} {extra}>{I(icon)}</button>'

def blk(icon, name, meta='', body='', foot='', cls='', bcls='', bstyle='', head_extra=''):
    """One chrome for every generated block (matches GenBlockChrome)."""
    m = f'<span class="mt">{meta}</span>' if meta else ''
    f = f'<div class="a2f">{foot}</div>' if foot else ''
    bs = f' style="{bstyle}"' if bstyle else ''
    return (f'<div class="a2 {cls}"><div class="a2h" style="padding-right:12px">{I(icon)}<span class="nm grow">{name}</span>{m}{head_extra}</div>'
            f'<div class="a2b {bcls}"{bs}>{body}</div>{f}</div>')

def chip(label, sel=False, pick=None, tog=False, icon=None, act=None, c=None, extra=''):
    a = ''
    if pick is not None: a += f' data-pick="{esc(str(pick))}"'
    if tog: a += ' data-tog="sel"' + (f' data-v="{esc(str(tog))}"' if tog is not True else '')
    if act: a += f' data-act="{act}"'
    if c is not None: a += f' data-ctx="{ctx(c)}"'
    ic = I(icon, 'xs') if icon else ''
    return f'<button class="chip{" sel" if sel else ""}"{a} {extra}>{ic}{label}</button>'

def tag(label, k=''): return f'<span class="tag {k}">{label}</span>'
def cite(n): return f'<span class="cite">{n}</span>'
def sw(on=False, p=''):
    return f'<button class="sw{" on" if on else ""}" role="switch" aria-label="toggle" data-tog="on" data-p="{p}"></button>'
def av(t, style=''): return f'<span class="av" style="{style}">{t}</span>'
def pb(pct, color=''):
    c = f';background:{color}' if color else ''
    return f'<div class="pb"><i style="width:{pct}%{c}"></i></div>'
def img(h, label='', icon='image', style=''):
    return f'<div class="img" style="height:{h}px;{style}">{I(icon,"l")}<span>{label}</span></div>'
def user(t): return f'<div class="user">{t}</div>'
def prose(t): return f'<p class="prose">{t}</p>'

SRC = {
 'a2ui':('A2UI v1.0 spec','https://a2ui.org/specification/v1.0-a2ui/'),
 'a2ui-basic':('A2UI basic catalog','https://a2ui.org/specification/v1.0-basic-catalog-implementation-guide/'),
 'a2ui-blog':('A2UI 1.0 launch post','https://developers.googleblog.com/en/a2ui-10-build-delightful-fast-reliable-agentic-experiences/'),
 'a2ui-0to1':('A2UI 0.9 to 1.0 changes','https://dev.to/gde/what-changes-with-the-a2ui-10-release-31eo'),
 'androidx':('androidx A2UI Compose','https://developer.android.com/develop/ui/compose/agentic/implement-components'),
 'uny':('uny/a2ui-compose','https://github.com/uny/a2ui-compose'),
 'riviera':('Riviera Home A2UI demo','https://a2ui-vgv-smart-home.web.app/'),
 'homeward':('Homeward A2UI demo','https://homeward-genui.web.app/'),
 'finance-demo':('Investing companion A2UI demo','https://finance-a2ui-v1.web.app/'),
 'vital':('Vital Loop A2UI demo','https://vital-loop-555131973673.us-central1.run.app/'),
 'lynx':('Lynx GenUI playground','https://lynx-stack.dev/genui/#/a2ui'),
 'flutter':('Flutter GenUI SDK','https://docs.flutter.dev/ai/genui/components'),
 'copilotkit':('CopilotKit: three kinds of generative UI','https://www.copilotkit.ai/blog/the-three-kinds-of-generative-ui'),
 'agui':('AG-UI Dojo','https://dojo.ag-ui.com/langgraph/feature/agentic_chat'),
 'openai':('OpenAI Apps SDK UI guidelines','https://developers.openai.com/apps-sdk/concepts/ui-guidelines'),
 'mcp':('MCP Apps','https://blog.modelcontextprotocol.io/posts/2026-01-26-mcp-apps/'),
 'adaptive':('Adaptive Cards explorer','https://adaptivecards.io/explorer'),
 'slack':('Slack Block Kit elements','https://docs.slack.dev/reference/block-kit/block-elements'),
 'discord':('Discord components','https://docs.discord.com/developers/components/reference'),
 'gchat':('Google Chat cards v2','https://developers.google.com/workspace/chat/api/reference/rest/v1/cards'),
 'aiel':('AI Elements','https://ui.shadcn.com/docs/ai-elements'),
 'toolui':('assistant-ui Tool UI','https://github.com/assistant-ui/tool-ui'),
 'ggenui':('Google Research: generative UI','https://research.google/blog/generative-ui-a-rich-custom-visual-interactive-user-experience-for-any-prompt/'),
 'claude':('Claude inline visuals','https://claude.com/blog/claude-builds-visuals'),
 'vercel':('Vercel AI SDK generative UI','https://ai-sdk.dev/docs/ai-sdk-ui/generative-user-interfaces'),
 'openui':('OpenUI (Thesys C1)','https://www.openui.com/docs'),
 'apple-live':('Apple HIG: Live Activities','https://developer.apple.com/design/human-interface-guidelines/live-activities'),
 'apple-snip':('Apple HIG: snippets','https://developer.apple.com/design/human-interface-guidelines/snippets'),
 'm3':('Material 3 components','https://developer.android.com/design/ui/mobile/guides/components/material-overview'),
 'telegram':('Telegram bot features','https://core.telegram.org/bots/features'),
 'raycast':('Raycast UI API','https://developers.raycast.com/api-reference/user-interface'),
 'pi':('Pi chat-mode blocks: docs/design/chat-mode/R-Blocks.html in the fork',''),
}

EXTRA_CSS = r'''
.bd{background:var(--mid);padding:36px 40px 48px;gap:22px;overflow:visible}
.bd h1{font-size:26px;line-height:34px;font-weight:600;letter-spacing:-.35px}
.bd h2{font-size:17px;line-height:24px;font-weight:600;letter-spacing:-.15px}
.lede{font-size:15px;line-height:22px;color:var(--muted);max-width:1000px}
.cols{column-gap:28px}
.cell{break-inside:avoid;margin:0 0 30px;display:flex;flex-direction:column;gap:8px;width:100%;max-width:412px}
.stg{background:var(--page);border:.85px solid var(--ov);border-radius:22px;padding:12px 10px;display:flex;flex-direction:column;gap:8px;box-shadow:var(--sh-c);overflow:hidden;height:auto}
.log{font-family:'JetBrains Mono',monospace;font-size:11px;line-height:16px;color:var(--muted);border:.5px dashed var(--dimtx);border-radius:8px;padding:5px 8px;white-space:pre-wrap;overflow-wrap:anywhere;min-height:28px}
.spec{font-size:12.5px;line-height:18px;padding:0 4px}
.sh{display:flex;align-items:center;gap:6px;flex-wrap:wrap;font-size:15px;line-height:22px;font-weight:600}
.tier{font-family:'JetBrains Mono',monospace;font-size:10.5px;line-height:15px;font-weight:500;letter-spacing:.4px;border-radius:5px;padding:1px 5px}
.tier.p{background:var(--highest);color:var(--text)}.tier.c{background:var(--sel);color:var(--accent)}.tier.x{background:var(--info);color:var(--warn)}
.cid{font-family:'JetBrains Mono',monospace;font-size:11px;color:var(--muted);font-weight:400}
.spec dl{margin:6px 0 0;display:grid;grid-template-columns:64px minmax(0,1fr);gap:3px 8px}
.spec dt{color:var(--muted);font-weight:500}.spec dd{margin:0;min-width:0;overflow-wrap:anywhere}
.spec dd.m{font-family:'JetBrains Mono',monospace;font-size:11px;line-height:17px}
.spec pre{margin:7px 0 0;font:11px/15px 'JetBrains Mono',monospace;background:var(--card);border:.5px solid var(--ov);border-radius:8px;padding:7px 8px;white-space:pre-wrap;overflow-wrap:anywhere;color:var(--code)}
.spec a,.lk{color:var(--link);text-decoration:underline;text-underline-offset:2px}
.vc{display:flex;flex-direction:column}.g2{gap:2px}.g4{gap:4px}.g6{gap:6px}.g8{gap:8px}.g10{gap:10px}.g12{gap:12px}
.wrap{flex-wrap:wrap}.jb{justify-content:space-between}.je{justify-content:flex-end}.as{align-items:flex-start}
.f11{font-size:11px;line-height:15px}.f12{font-size:12px;line-height:16px}.f13{font-size:13px;line-height:19px}.f14{font-size:14px;line-height:20px}.f15{font-size:15px;line-height:22px}.f20{font-size:20px;line-height:26px;letter-spacing:-.2px}
.b5{font-weight:500}.b6{font-weight:600}.tc{text-align:center}.ok{color:var(--ok)}.er{color:var(--err)}.wn{color:var(--warn)}
.hid{display:none!important}
.fld{width:100%;height:44px;border-radius:12px;border:1px solid var(--bm);background:var(--page);padding:0 12px;font:inherit;font-size:15px;color:var(--text)}
.fld::placeholder{color:var(--dimtx)}.fld:focus{outline:2px solid var(--accent);outline-offset:-1px}
textarea.fld{height:auto;padding:10px 12px;line-height:22px;resize:none;display:block}
.fld.bad{border-color:var(--err)}.lbl{font-size:13px;line-height:18px;font-weight:500;color:var(--muted)}
.hint{font-size:12px;line-height:16px;color:var(--muted)}.hint.e{color:var(--err)}
input[type=range]{width:100%;accent-color:var(--accent);height:28px;margin:0}
.stp{display:inline-flex;align-items:center;border:1px solid var(--bm);border-radius:12px;overflow:hidden;background:var(--page)}
.stp button{width:44px;height:44px;display:flex;align-items:center;justify-content:center;color:var(--muted)}
.stp b{min-width:52px;text-align:center;font-weight:600;font-size:16px}
.chk{width:20px;height:20px;border-radius:6px;border:1.5px solid var(--dimtx);flex:none;display:flex;align-items:center;justify-content:center;color:transparent}
.sel>.chk{background:var(--accent);border-color:var(--accent);color:var(--card)}
.sel>.st{text-decoration:line-through;color:var(--muted)}
.li{display:flex;align-items:center;gap:10px;padding:9px 0;width:100%;min-height:44px;position:relative}
.li+.li{border-top:.5px solid var(--ov)}
.pb{height:6px;border-radius:3px;background:var(--mid);overflow:hidden;flex:1}.pb i{display:block;height:100%;background:var(--accent);border-radius:3px}
.av{width:32px;height:32px;border-radius:50%;background:var(--sel);color:var(--accent);display:flex;align-items:center;justify-content:center;font-size:12px;font-weight:600;flex:none}
.tile{border-radius:12px;border:.5px solid var(--ov);background:var(--page);padding:10px 12px;min-width:0}
button.tile{display:block;width:100%}
.tile.sel{border:1px solid var(--accent);background:var(--sel)}
.big{display:block;font-size:22px;line-height:28px;font-weight:600;letter-spacing:-.3px}
.up{color:var(--ok)}.dn{color:var(--err)}
.btn.d{background:var(--te);color:var(--err)}.btn.sm{height:32px;font-size:13px;padding:0 12px}.btn.o{background:none;border:1px solid var(--bm)}
.btn.w{width:100%}.btn[disabled]{opacity:.45;cursor:default}
.img{border-radius:12px;background:var(--mid);display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px;color:var(--muted);font-size:12px;border:.5px solid var(--ov);flex:none}
.star{color:var(--dimtx);width:44px;height:44px;display:flex;align-items:center;justify-content:center}.star.sel{color:var(--warn)}.star.sel .ic{fill:currentColor}
.g2c{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}.g3c{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px}.g4c{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:6px}
.cal{display:grid;grid-template-columns:repeat(7,minmax(0,1fr));gap:2px;text-align:center}
.day{height:36px;border-radius:10px;display:flex;align-items:center;justify-content:center;font-size:13px;width:100%}
.day.sel{background:var(--accent);color:var(--card);font-weight:600}.day.in{background:var(--sel);border-radius:0}.day.off{color:var(--dimtx)}
.hs{display:flex;gap:8px;overflow-x:auto;padding-bottom:2px;scrollbar-width:none}.hs>*{flex:none}
.cb{font-family:'JetBrains Mono',monospace;font-size:12px;line-height:18px;background:var(--dim);border-radius:10px;padding:8px 10px;overflow:hidden;white-space:pre-wrap;overflow-wrap:anywhere}
.dark .cb{background:#0A0B0D}
.add{background:var(--ts);color:var(--ok)}.del{background:var(--te);color:var(--err)}
.ln{display:block;padding:0 6px;border-radius:3px}
.bar{border-radius:5px 5px 2px 2px;background:var(--t-low);flex:1;min-width:0}.bar.hot{background:var(--accent)}
.dotm{width:8px;height:8px;border-radius:50%;background:var(--accent);flex:none}
.rail{position:relative;padding-left:18px}.rail::before{content:'';position:absolute;left:5px;top:6px;bottom:6px;width:1.5px;background:var(--bm)}
.rail .ev{position:relative;padding:3px 0 9px}.rail .ev::before{content:'';position:absolute;left:-17px;top:8px;width:9px;height:9px;border-radius:50%;background:var(--card);border:2px solid var(--accent)}
.rail .ev.mu::before{border-color:var(--dimtx)}
.sn{border-radius:10px;background:var(--info);padding:8px 10px;font-size:13px;line-height:18px;border:.5px solid var(--ov)}
.kb{border-radius:10px;background:var(--mid);padding:6px;display:flex;flex-direction:column;gap:6px;min-width:0}
.kc2{border-radius:8px;background:var(--card);border:.5px solid var(--ov);padding:6px 8px;font-size:12px;line-height:16px}
.bn{border-radius:12px;padding:9px 12px;display:flex;gap:8px;align-items:flex-start;font-size:13px;line-height:19px}
.bn.i{background:var(--sel)}.bn.w{background:var(--info)}.bn.e{background:var(--te)}.bn.s{background:var(--ts)}
.mapbg{position:relative;border-radius:12px;overflow:hidden;background:var(--ts);border:.5px solid var(--ov)}
.mp{position:absolute;width:26px;height:26px;border-radius:50% 50% 50% 0;transform:translate(-50%,-100%) rotate(-45deg);background:var(--accent);display:flex;align-items:center;justify-content:center;border:2px solid var(--card)}
.mp b{transform:rotate(45deg);color:var(--card);font-size:11px;font-family:'JetBrains Mono',monospace}
.sep{height:.5px;background:var(--ov);margin:2px 0}
.swt{width:36px;height:36px;border-radius:50%;border:2px solid var(--card);box-shadow:0 0 0 1px var(--bm);flex:none}.swt.sel{box-shadow:0 0 0 2px var(--accent)}
.note{background:var(--card);border:.5px solid var(--ov);border-radius:16px;box-shadow:var(--sh-c);padding:14px 16px;font-size:13px;line-height:19px}
.note h2{margin-bottom:4px}.note code,.lede code{font-family:'JetBrains Mono',monospace;font-size:12px;color:var(--code)}
.tgl{position:fixed;right:12px;bottom:12px;z-index:9;box-shadow:var(--sh-f)}
'''

FONT = '<link href="https://fonts.googleapis.com/css2?family=IBM+Plex+Sans:wght@400;500;600&family=JetBrains+Mono:wght@400;500&display=swap" rel="stylesheet">'

# One delegated handler drives every interactive mock. It logs what the renderer would emit:
# local data-model writes (two-way bindings) and A2UI `action` events sent to the agent.
ACT_JS = r'''function(e){
  var t=e.target; if(!t||!t.closest) return;
  var cell=t.closest('.cell')||t.closest('.scr')||document.body;
  var dm=cell._dm||(cell._dm={});
  var log=function(s){var l=cell.querySelector('.log');if(l)l.textContent=s;
    var m=/^dataModel  (\S+) = (.*)$/.exec(s); if(m){try{dm[m[1]]=JSON.parse(m[2]);}catch(x){}}};
  var resolve=function(v){ if(typeof v!=='string'||v.charAt(0)!=='/') return v; if(v in dm) return dm[v];
    var o={},n=0; for(var k in dm){ if(k.indexOf(v+'/')===0){o[k.slice(v.length+1)]=dm[k];n++;} } return n?o:v; };
  var path=function(el){var g=el.closest('[data-g]');return (g?g.getAttribute('data-g'):'')+(el.getAttribute('data-p')||'');};
  if(e.type==='input'){
    var p=t.getAttribute('data-p'); if(!p) return;
    var v=t.value; var outs=cell.querySelectorAll('[data-out="'+p+'"]');
    for(var i=0;i<outs.length;i++){outs[i].textContent=(outs[i].getAttribute('data-pre')||'')+v+(outs[i].getAttribute('data-suf')||'');}
    var sg=t.closest('[data-sumg]');
    if(sg){var s=0,rs=sg.querySelectorAll('input[type=range]');for(var j=0;j<rs.length;j++)s+=Number(rs[j].value);
      var tt=sg.querySelector('[data-total]');if(tt){tt.textContent=s+'%';tt.style.color=s===100?'var(--ok)':'var(--err)';}}
    var rq=t.getAttribute('data-match');
    if(rq){var b=cell.querySelector('[data-need]');if(b){b.disabled=(v!==rq);}}
    log('dataModel  '+p+' = '+JSON.stringify(v)); return;
  }
  var el=t.closest('[data-pick],[data-tog],[data-rate],[data-step],[data-move],[data-act],[data-swap]'); if(!el) return;
  if(el.disabled) return;
  if(el.hasAttribute('data-pick')){
    var g=el.closest('[data-g]')||cell; var all=g.querySelectorAll('[data-pick]');
    for(var k=0;k<all.length;k++){all[k].classList.remove('sel');all[k].classList.remove('on');}
    el.classList.add(el.tagName==='BUTTON'&&el.parentNode.classList.contains('seg')?'on':'sel');
    log('dataModel  '+(g.getAttribute?g.getAttribute('data-g')||'/value':'/value')+' = '+JSON.stringify(el.getAttribute('data-pick')));
  }
  if(el.hasAttribute('data-tog')){
    var c=el.getAttribute('data-tog'); var on=el.classList.toggle(c);
    if(el.getAttribute('role')==='switch'||el.getAttribute('role')==='checkbox') el.setAttribute('aria-checked',on?'true':'false');
    var g2=el.closest('[data-g]');
    if(el.hasAttribute('data-v')&&g2){var vs=[],ss=g2.querySelectorAll('[data-v].'+c);for(var m=0;m<ss.length;m++)vs.push(ss[m].getAttribute('data-v'));
      log('dataModel  '+g2.getAttribute('data-g')+' = '+JSON.stringify(vs));}
    else log('dataModel  '+path(el)+' = '+on);
  }
  if(el.hasAttribute('data-rate')){
    var n=Number(el.getAttribute('data-rate')); var st=el.parentNode.querySelectorAll('[data-rate]');
    for(var q=0;q<st.length;q++){st[q].classList.toggle('sel',Number(st[q].getAttribute('data-rate'))<=n);}
    log('dataModel  '+path(el.parentNode)+' = '+n);
  }
  if(el.hasAttribute('data-step')){
    var box=el.closest('.stp'); var o=box.querySelector('b'); var nv=Number(o.getAttribute('data-n')||o.textContent)+Number(el.getAttribute('data-step'));
    var mn=Number(box.getAttribute('data-min')||0), mx=Number(box.getAttribute('data-max')||99); nv=Math.max(mn,Math.min(mx,nv));
    o.setAttribute('data-n',nv); o.textContent=nv+(box.getAttribute('data-suf')||''); log('dataModel  '+path(box)+' = '+nv);
  }
  if(el.hasAttribute('data-move')){
    var row=el.closest('[data-row]'); var par=row.parentNode; var d=el.getAttribute('data-move');
    if(d==='up'&&row.previousElementSibling) par.insertBefore(row,row.previousElementSibling);
    if(d==='down'&&row.nextElementSibling) par.insertBefore(row.nextElementSibling,row);
    var ord=[],rr=par.querySelectorAll('[data-row]');for(var r=0;r<rr.length;r++)ord.push(rr[r].getAttribute('data-row'));
    log('dataModel  '+(par.getAttribute('data-g')||'/order')+' = '+JSON.stringify(ord));
  }
  if(el.hasAttribute('data-swap')){
    var pr=el.getAttribute('data-swap').split('>'); var a=cell.querySelector('[data-id="'+pr[0]+'"]'), b2=cell.querySelector('[data-id="'+pr[1]+'"]');
    if(a)a.classList.add('hid'); if(b2)b2.classList.remove('hid');
  }
  if(el.hasAttribute('data-act')){
    var cx=el.getAttribute('data-ctx'); var co={}; try{co=JSON.parse(cx||'{}');}catch(x){}
    for(var kk in co){co[kk]=resolve(co[kk]);}
    var l2=cell.querySelector('.log'); if(l2) l2.textContent='action  {"name":"'+el.getAttribute('data-act')+'","surfaceId":"'+(cell.getAttribute('data-sid')||'s1')+'","context":'+JSON.stringify(co)+'}';
  }
}'''

TIER = {'P':('p','PRIMITIVE'),'C':('c','COMPOSITE'),'X':('x','CANVAS')}

def spec_html(it):
    k, label = TIER[it['tier']]
    rows = []
    def row(dt, dd, mono=False):
        if dd: rows.append(f'<dt>{dt}</dt><dd{" class=\"m\"" if mono else ""}>{dd}</dd>')
    row('Use when', esc(it.get('when','')))
    row('Data', esc(it.get('data','')), True)
    acts = it.get('actions') or 'none (display only)'
    row('Actions', esc(acts), True)
    row('Streaming', esc(it.get('stream','')))
    row('A11y', esc(it.get('a11y','')))
    links = ', '.join((f'<a href="{SRC[s][1]}">{esc(SRC[s][0])}</a>' if SRC[s][1] else esc(SRC[s][0])) for s in it.get('src', []))
    row('Sources', links)
    j = esc(it.get('a2ui','')).replace('{{','{ {').replace('}}','} }')
    pre = f'<pre>{j}</pre>' if j else ''
    cid = it.get('cid') or it['name']
    return (f'<div class="spec"><div class="sh"><span>{esc(it["name"])}</span><span class="tier {k}">{label}</span>'
            f'<span class="cid">{esc(cid)}</span></div><p>{esc(it["purpose"])}</p><dl>{"".join(rows)}</dl>{pre}</div>')

def cell_html(it, dark=False):
    stage = 'scr dark stg' if dark else 'stg'
    log = '' if it.get('nolog') else '<div class="log" aria-live="polite">tap or drag in the mock: the emitted event shows here</div>'
    if dark:
        return f'<div class="cell" data-sid="{it["id"]}"><div class="{stage}">{it["mock"]}</div><div class="spec"><div class="sh"><span>{esc(it["name"])}</span><span class="tier p">DARK</span></div></div></div>'
    return f'<div class="cell" data-sid="{it["id"]}"><div class="{stage}">{it["mock"]}</div>{log}{spec_html(it)}</div>'

EXTRA_CSS += r'''
.note a{color:var(--link)}
.tc button,.tc>.tile{text-align:center}
.navp{padding:10px;font-family:'IBM Plex Sans',system-ui,sans-serif;font-size:14px}
@media(max-width:700px){.rg{grid-template-columns:minmax(0,1fr)!important}}
.sfc>.scr .feed{flex:none}
@media(max-width:900px){.sfc{padding:10px!important}}
'''
