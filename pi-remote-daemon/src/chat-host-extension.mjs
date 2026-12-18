// The host-only half of Chat as an extension, for the packaged Chat (openspec add-packaged-chat-switch).
// It enforces the same restrictions as the built-in and answers pi-chat's provider request with the
// daemon's sources, search and A2UI guidance. The guidance text and the tool come from pi-chat.
import { chatEnforcement, chatOpen, chatSearch, chatSources, chatSurfaces, chatWeb } from './chat-host.mjs'

export default function chatHost(pi) {
  const web = chatWeb()
  chatEnforcement(pi, chatOpen())
  pi.events.on('pi-chat:discover', request => request.reply({
    sources: chatSources(web),
    guidance: chatSurfaces(),
    search: (args, signal) => chatSearch(args, signal, web),
  }))
}
