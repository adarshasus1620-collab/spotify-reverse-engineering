# PrivateMusic adaptive navigation

Phase B.1.5 keeps the existing single activity, `AppUiState.backStack` and selected preview track. The sidebar and compact controls issue the same tab actions. A sidebar playlist shortcut creates the path Library → Playlist Details in one state update. Privacy highlights Settings. Player and Queue retain their browsing origin.

## Layout and state

- `AdaptiveLayoutPolicy` chooses a sidebar at 840 dp of usable width and 480 dp of usable height. It keeps its playlist shortcuts and saved favorites.
- Home, Search, Your Library, Settings and Create appear in that order. Only the first four are destinations. Create opens the existing validated playlist dialog and preserves the current tab.
- In windows without a sidebar the mini-player sits above a full-width glass bar, with equal columns and text below each icon. Both surfaces share the same margins and a 760 dp width limit. Short windows use smaller vertical spacing. Labels can wrap. The row scrolls when text scaling or a narrow window would otherwise compromise touch targets.
- Safe drawing insets apply once at the scaffold boundary. Floating controls hide while the software keyboard occupies the bottom inset. Screens use the measured bottom slot plus spacing **inside** their scrollable content. This allows scrolling behind the glass and leaves room for the final item above it.
- A saveable state holder keeps independent scroll positions using destination keys and playlist IDs. The sidebar retains its own lazy list state across layout switches. Window resizing never submits a navigation action.

## Rendering and behavior

The dock uses a shaped rim, directional reflections, cover color and shadow. On hardware-accelerated API 31+ windows that pass the existing rendering budget, a Compose graphics layer records the scaffold body once per redraw. Each glass background draws its aligned region with a 14 dp blur. The foreground, dock and snackbar stay outside the source. Only the glass backgrounds use blur. No bitmap readback, screenshot storage or physical refraction is involved.

The dock fades the scrolling layer to the theme background from 16 dp above the dock to 26 dp inside it. This covers the gap between the mini-player and tabs, including when text grows. A pointer shield keeps taps in the gap from opening covered rows. Each lens uses an opaque undercoat beneath its translucent finish so only the diffused source can show through. Older and constrained devices skip the source layer and blur and use the artwork palette for a soft color wash. Validate both paths over bright artwork and high-contrast text.

The selection lens follows the accent and springs between tab positions, including Search. The indicator mirrors for right-to-left layouts. The mini-player retains its track crossfade. Its disabled transport indicators have no playback action.

## Settings and Privacy

Settings uses the existing theme and accent preferences. Follow system selects the system theme. Turning it off keeps the current device appearance by saving Light or Dark. Choosing a preview directly also switches to manual appearance. Each named accent has a radio button, a checkmark and a 48 dp target.

Privacy opens as a child of Settings. At 720 dp of remaining width or more, multiplied by the font scale when above 100%, both panes can appear together. Each pane scrolls independently. Resizing to a narrower width keeps the dashboard open. Back returns to the settings list.

The dashboard describes this build. Playlists use local JSON, appearance preferences use DataStore, and favorites persist in a separate local JSON document. Android backup and transfer rules express the intended exclusions. Device-specific behavior requires verification. The HTTPS address validator has no connected network client. Filtering and statistics are unavailable. Revisit these statements when permissions, storage or providers change.

## Player and Queue

The full-window player overlays the original browse destination. The underlying layout retains its scroll state and mini artwork anchor. Once fully expanded the host skips drawing the browser. Now Playing follows the app appearance and switches system icon contrast with it. Queue retains its dark backdrop and light icons. Both keep controls within safe drawing insets.

Tap the mini-player or drag its artwork or metadata up. Drag the expanded cover or header down to dismiss. Distance and release velocity determine whether the spring completes or returns. A fresh drag interrupts settling. Shared cover movement uses measured root positions and graphics-layer transforms. Reduced motion removes spatial travel, and disabled motion snaps the release. Buttons and Android Back provide alternatives.

The bounded artwork cache supplies both cover sizes. Now Playing uses the cover palette for the vertical gradient, ambient glow around the artwork and a smaller reflection near the controls. Eligible hardware also blurs a small cover thumbnail before scaling it. There is no live full-screen blur.

Player controls use locally scoped glass colors, directional highlights and a thin rim. The lightweight path skips thumbnail blur, secondary button shadows and most radial reflections. Available actions use the existing spring press feedback. Disabled transport and volume controls have no click action. The preview rail stays at zero with no thumb or seek action. The chosen accent colors the filled portion when a nonzero position is supplied.

Queue lists the selected preview separately and the other previews in catalog order. It opens beside the player when the adaptive policy permits. Selecting a row returns to Player with the new preview ID. Closing Queue leaves the selection unchanged. Saved favorites, track information, selection and navigation are available. Progress, volume, transport, shuffle and repeat are unavailable. There is no audio, persistent play history, automatic advance or queue editing.

## Device verification checklist

1. Scroll to the last row on Home, switch tabs and return. Check the restored position, clearance above the glass and visible content behind it.
2. Switch rapidly between Library, Search and Settings. Open Privacy, then return. Check selection, color contrast and keyboard focus.
3. Open a preview from Search, select another track in Queue and minimize. Verify the same artwork, title and artist. Confirm that tapping unavailable transport controls cannot open the content underneath.
4. Rotate and resize, open and dismiss the keyboard, and switch between gesture and three-button navigation. Repeat with increased font scale and animations disabled.
5. On an expanded window, open two playlist shortcuts and use Back. Verify the Library parent, saved favorites and Settings and Create access.
6. Interrupt cover expansion and swipe dismissal in both directions. Check contrast from Light mode, short landscape scrolling and the tablet Queue panel.
7. On the Galaxy A03 Core, check TalkBack, light and dark themes, scroll frame deadlines and memory during repeated transitions. Compare against the previous build under matching conditions.
8. Check all five covers in Light and Dark. Verify the Play glyph, title, artist, time labels and preview notice remain readable. Check Favorite and Queue with each accent and confirm that TalkBack exposes no playback or seek action.

9. In Settings, toggle Follow system, change Android appearance, turn the switch off and restart the app. Verify the chosen theme and accent. Check that audio and filtering status rows have no action.
10. Open Privacy, resize across the two-pane threshold, then return using both the visible button and Android Back. With TalkBack and 200% text, check heading order, switch and radio states, keyboard navigation, the last row above the dock and the playlist name field with the keyboard visible.

11. Scroll high-contrast text behind the dock. Inspect the gap in Light and Dark, then tap in the gap and confirm the list does not open a row. Repeat with large text in short landscape windows.

Compilation of instrumentation sources does not establish runtime behavior. Physical-device visual quality and performance require measurements.
