# PrivateMusic discovery and collections

Phase C.3 combines imported tracks, the bundled preview catalog, persistent favorites and local playlists. Track IDs resolve independently of titles and display order. Unresolved references remain in the stored collection. The Library supports independent favorite sorting by date or title. Search matches playlist names and descriptions. It does not derive genres, recommendations, popularity or listening history. Opening a track displays its details in the existing player. No audio is started.

## Import and reconnection

Use Import music on Home, in Your Library or in Settings. Scan device requests READ_EXTERNAL_STORAGE on API 24–32 and READ_MEDIA_AUDIO from API 33. Scans query the indexed music collection per mounted volume where supported. Choose files and Choose folder use read-only persisted system document grants. A picker can restrict roots or return documents managed by another provider. Choose local content. PrivateMusic has no Internet permission and never writes audio. A provider can have separate network behavior.

Rescan a source explicitly to detect changes. Import runs in the application process, survives activity recreation and can stop on process death. Cancel is cooperative between provider calls. An interrupted scan never publishes its partial traversal. A complete scan can mark an unseen track missing. Disconnected or inaccessible locations retain metadata and saved references. Use Relink on an unavailable entry to choose the same recording and retain its ID. If another entry already owns the selection, the operation is refused. Rescanning is required after restoring access.

Metadata uses provider tags and Android media APIs. MP3, AAC, M4A, FLAC, WAV, Vorbis, Opus and other container variants depend on the provider and device. Discovery does not establish decoder support. Transport and playback queue operations remain unavailable. Added and updated counts refer to catalog changes, not files copied. The app does not copy audio.

## Browsing

- Home links to the corresponding Library filters and shows recently imported songs, albums, artist shortcuts and bundled previews. A playlist shelf appears only when local playlists exist.
- Search matches the trimmed query against title, artist and album text without regard to case. All also includes named albums, artists and local playlists. The first match in catalog and category order is featured once. A filter narrows the result type. With an empty query, selecting a category shows that collection. All returns to browse.
- Library keeps playlist creation order choices separate from the alphabetical sort for catalog items. Sorting changes presentation only. The filter, grid mode and sort choices use Compose saved state. They are not written to the playlist or preference stores.
- Playlist covers use the first four recognized IDs in saved order. Missing IDs retain their place in the track count and appear as unavailable rows. Empty artwork uses the playlist glyph. A saved song is excluded from the add list.
- On wide windows the existing layout policy can show Library alongside a selected playlist. Choosing another playlist replaces the current detail destination. Back returns to the original parent. Resizing does not submit a playlist operation.
- The actions menu requests deletion through the existing confirmation state. Only a successful repository deletion dismisses the details screen. Creation keeps invalid input available for editing.

## Physical acceptance checklist

Use only disposable fixtures for moved, malformed, missing and renamed media. Test permission denial and revocation, file selection without device permission, nested folders, overlapping sources, rescans, cancellation, restart, removable storage and relinking. Check mixed favorites, playlist references and order before and after. Confirm that no audio plays. Verify legacy API levels and several document providers separately.

1. Open each quick link, return to Home, and scroll both shelves. Create a playlist and verify its shelf and artwork.
2. Search by song, artist, album and playlist. Switch filters, try an unmatched query and clear it. Check keyboard and bottom control clearance.
3. Switch between grid and list. Check creation time and alphabetical order with mixed-case names and duplicate names.
4. Try blank and overlong playlist names. Add tracks one at a time and check 0, 1 and multiple track counts, cover layouts, saved order and duplicate prevention. Cancel a deletion before confirming one.
5. Rotate during an open dialog. Resize across the detail pane threshold. Open a preview and return. Check selected track, query, playlist and scroll position.
6. Repeat in Light and Dark, with increased font scale, TalkBack and animations disabled. Measure scrolling, image decoding and frame timing on the Galaxy A03 Core.

The checklist requires device execution. Compiling instrumentation tests alone does not verify these interactions.
