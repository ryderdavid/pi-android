## Decisions

- D1. Order in the bar: overflow, search, view, +. The + is the chat header's, in the same corner. Tree keeps its own two buttons after the overflow.
- D2. The view menu: Recent or By project; This project only; Named only; and with By project, A–Z order and forks as a tree. The count is its last line. The view button has a dot while something is filtered out.
- D3. While searching, or while a filter is on, one line above the list shows the filters as chips that clear themselves, the search order, and the count or an error.
- D4. Back closes the search before it closes the drawer. The handler is composed when the search opens, so it is newer than the drawer's.
- D5. The dock is the earlier `piBottomDock`, with the list running 24 dp beneath it. The row is at least 74 dp, his body 84 dp, always at least 10 dp above the edge. It is absent while searching or while the keyboard is open. Trouble shows after two seconds.
- D6. What he is doing is only in the live view, so the drawer holds that connection open while he works. Reading state is not affected: only an explicit call marks him read.
