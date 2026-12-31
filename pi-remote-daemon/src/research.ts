// Research, the place to look things up (openspec add-research-tab). It works in what was Scratch: same folder, same chats.

/** Work with projects and releases, and what belongs to the assistant that acts for the owner (D6). */
export const WITHOUT_PACKAGES=['@hyxi/pi-openspec','pi-beads','pi-goal-loop','pi-spec-loop','pi-handoff','pi-sign-off','pi-mainline','pi-jobs','pi-design-boards',
  'pi-activity','pi-feed','pi-routines','pi-outbox']
/** Skills from the owner's shared folders that are about coding work. Those of a package go with it. */
export const WITHOUT_SKILLS=['beads','openspec*','paseo*','skill-creator']

/** For the host (focus.mjs). Its own folder may still have instructions; those for coding stand above it. */
export const researchArgs=()=>[...WITHOUT_PACKAGES.flatMap(p=>['--without-package',p]),...WITHOUT_SKILLS.flatMap(s=>['--without-skill',s]),'--own-instructions']
