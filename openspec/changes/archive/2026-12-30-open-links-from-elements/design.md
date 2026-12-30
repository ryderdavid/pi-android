## Decisions

### D1. A block of its own
`Link {child, url, label}`. A property on `Press` or `Button` would make an older app refuse the whole card; a block that the app has not named gets a stand-in (assistant-made-elements D2, D3), here simply its `child`. `Press` keeps changing the card, `Button` keeps sending messages.

Inside a `Link` nothing else can be tapped: no `Link`, `Press`, `Fold`, `Button`, `Tabs`, `Modal` or field. An `Image` that waits for a tap still loads on it.

### D2. The address
In a finished card it is written out: https, a host name in plain ASCII with a dot, no number address, no user name, no port, at most 2000 characters. Anything else and the card is refused, as for every broken part. `label` says what opens, for a screen reader.

The package takes `url` only from an input of type `url` (`{{item.link}}` and nothing around it). A definition with an address in it is refused as before. If the data has no address, the `child` stands alone.

### D3. A tap
Opens the page as a link in his text does, without a question: in the browser, or in the shop's app if Android gives it the address. The host stands under the content with an outward arrow, always, and is read out with the label, since the words on a card can say anything.

One case asks first, with the full address (`A2uiLinkConfirm`): an address with a query or a fragment, or longer than 200 characters, that no web tool returned. It could carry something private that hostile text put there.

It sends no action, so nothing folds, no turn starts, and it is no approval. It also works on a card that is answered or offline.

### D4. The split
| pi-android, this branch | pi-studio-extensions |
|---|---|
| block, rules, drawing, `contract.json`, `cases.json` | copies of both, `url` only from an input, stand-in, guide |

## Component inventory

| Element | Existing part |
|---|---|
| Tap | `piClickable` |
| Host | `PiType.caption`, `PiIcons.OpenInNew` |
| Question | `A2uiLinkConfirm` |
