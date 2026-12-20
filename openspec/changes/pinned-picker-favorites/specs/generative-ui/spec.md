## MODIFIED Requirements

### Requirement: Pi-ui compatibility
Existing `pi-ui` fences SHALL keep rendering cleanly across phone widths, including comparison card footers that combine a recommendation tag, explanatory note, and multiple source citations.

#### Scenario: Comparison card footer with recommendation, note, and citations
- **WHEN** a `pi-ui` comparison card specifies `recommended`, `note`, and multiple `sources`
- **THEN** the `Recommended` tag and citation chips render in a wrapping row above the `note`, and the `note` spans the full width of the card footer without being squeezed into a narrow vertical column

#### Scenario: Many citation badges in a block footer
- **WHEN** a `pi-ui` block footer contains more citation chips than fit on one line beside sibling elements
- **THEN** `GenCitations` wraps onto additional lines without clipping or pushing action buttons off-screen
