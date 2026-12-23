# PrivateMusic discovery and collections

Phase C.2 uses the bundled preview catalog, persistent favorites and local playlists. Track IDs resolve independently of titles and display order. Unresolved references remain in the stored collection. The Library supports independent favorite sorting by date or title. Search matches playlist names and descriptions. It does not derive genres, recommendations, popularity or listening history. Opening a track selects the existing preview player. No audio is started.

## Browsing

- Home links to the corresponding Library filters and shows preview album covers, artist shortcuts and songs. A playlist shelf appears only when local playlists exist.
- Search matches the trimmed query against title, artist and album text without regard to case. All also includes named albums, artists and local playlists. The first match in catalog and category order is featured once. A filter narrows the result type. With an empty query, selecting a category shows that collection. All returns to browse.
- Library keeps playlist creation order choices separate from the alphabetical sort for catalog items. Sorting changes presentation only. The filter, grid mode and sort choices use Compose saved state. They are not written to the playlist or preference stores.
- Playlist covers use the first four recognized preview IDs in saved order. Missing IDs retain their place in the track count and appear as unavailable rows. Empty artwork uses the playlist glyph. A saved song is excluded from the add list.
- On wide windows the existing layout policy can show Library alongside a selected playlist. Choosing another playlist replaces the current detail destination. Back returns to the original parent. Resizing does not submit a playlist operation.
- The actions menu requests deletion through the existing confirmation state. Only a successful repository deletion dismisses the details screen. Creation keeps invalid input available for editing.

## Physical acceptance checklist

1. Open each quick link, return to Home, and scroll both shelves. Create a playlist and verify its shelf and artwork.
2. Search by song, artist, album and playlist. Switch filters, try an unmatched query and clear it. Check keyboard and bottom control clearance.
3. Switch between grid and list. Check creation time and alphabetical order with mixed-case names and duplicate names.
4. Try blank and overlong playlist names. Add tracks one at a time and check 0, 1 and multiple track counts, cover layouts, saved order and duplicate prevention. Cancel a deletion before confirming one.
5. Rotate during an open dialog. Resize across the detail pane threshold. Open a preview and return. Check selected track, query, playlist and scroll position.
6. Repeat in Light and Dark, with increased font scale, TalkBack and animations disabled. Measure scrolling, image decoding and frame timing on the Galaxy A03 Core.

The checklist requires device execution. Compiling instrumentation tests alone does not verify these interactions.
