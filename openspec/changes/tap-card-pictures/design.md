# Design

1. **Which pictures.** Each surface keeps the pictures that it draws, with their places, and orders them as they stand, from top to bottom. Only those that have loaded are in the viewer. Icons and avatars are left out.
2. **Who owns the tap.** What is tapped itself takes the pictures of the surface away from its children (`LocalCardPictures provides null`).
3. **Where the viewer is.** At the root of the app, because a row of a chat can leave the list while the viewer is open.
4. **What it shows.** The bytes as they came, kept beside the decoded pictures, at most 16 MiB and cleared with them. When they are gone, the decoded picture.

Component inventory: `PiImageViewer`, unchanged.
