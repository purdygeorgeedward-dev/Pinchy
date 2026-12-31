# Pinchy developer handoff

Pinchy is an Android file manager forked from [Material Files](https://github.com/zhanghai/MaterialFiles) by Hai Zhang, GPL-3.0. Keep the author's copyright headers, the LICENSE file and the credit in the app.

Upstream base: commit `93c3339` on `master` (version 1.7.5).

## How to work here

- Work in small batches, one commit per feature, so each can be tested alone on the phone.
- Push only. No build unless the owner asks. The workflow no longer runs on an ordinary push; it runs on a `build/**` branch or by hand (`.github/workflows/android.yml`).
- Comment out code instead of deleting it.
- Add a dated line to the push log below for every push.
- Read the code before saying what the app does.
- The owner works only from an Android phone.

## The feature list (owner's words, Dec 29, 2026)

1. Pinch zoom for files and folders and the text.
2. Spawn a second window, either side by side or stacked.
3. Turn thumbnail views on and off (gallery view)
4. Custom colors and custom folder icons and custom fonts.
5. Hide and unhide folders or files with encryption and biometrics.
6. Thumbnail control.
7. Shredder wipes.
8. Ftp server and client built in.
9. Install/uninstall apps built in.
10. No monkeys.

## Already in the fork (read in the code, not tried on a phone)

- GitHub drives and Push to GitHub (added Dec 30, `provider/github/`, `storage/GitHub*`, `storage/EditGitHub*`). User guide: [GITHUB.md](GITHUB.md). Not tried on a phone.
- Bookmarks of folders, shown in the side menu (upstream). Since Dec 30 the top of a drive takes the drive's name (`navigation/BookmarkDirectories.kt`).
- List and grid views (`filelist/FileViewType.kt`), with thumbnails.
- "New window" opens a second copy as its own task. It does not place the two side by side.
- FTP server (`ftpserver/`) and FTP, FTPS, FTPES client (`provider/ftp/`), plus SFTP, SMB and WebDAV.
- APK files can be viewed or handed to the system installer. No uninstall and no installed-app list.
- A theme color picker and night mode (`theme/`).
- Show or hide dot files. No encrypted hiding, no biometrics, no shredder.
- Pinch zoom in the file list, grid and text editor (added by batch 1, `ui/PinchZoom.kt`).

## Plan

| Batch | List items | What | State |
|---|---|---|---|
| 0 | setup | Manual builds, Pinchy name, upstream Firebase reporting off | pushed |
| 1 | 1 | Pinch zoom: file list and grid, then text editor | built in 0.1.0-alpha.1, not tried on a phone |
| 2 | 2 | Two panes inside the app, side by side or stacked | pushed, not built |
| 3 | 3, 6 | Thumbnails on/off, gallery view, thumbnail options | |
| 4 | 4 | Custom colors, folder icons, fonts | folder styles pushed; colors and fonts left |
| 5 | 5 | Encrypted hidden folder, unlocked by biometrics | |
| 6 | 7 | Shredder | |
| 7 | 9 | Installed apps, uninstall, install | |
| 8 | 8 | Try FTP server and client on the phone, fix what is missing | |

## To test batch 1 on the phone

- Pinch in list view and grid view: rows, icons, thumbnails and names change size; the grid changes columns.
- Pinch close to normal size snaps back to normal.
- Close and reopen: the size is remembered.
- Pinch must not open a file, select it, or trigger pull to refresh.
- Text editor: pinch changes the text size; one finger still scrolls and selects.

## Owner requests, Dec 29, 2026 (after 0.1.0-alpha.1)

"Pinchy needs the option to use two boxes(windows) so they are stacked or side by side. Default should be stacked in portrait and side by side in landscape (adaptive). Lists need much much tighter vertical space between folders and files. Need theme options for folder styles."

- Tight list: list rows are as tall as their content, about 40dp at normal zoom (was 72dp). `res/layout/file_item_list.xml`. Grid unchanged.
- Folder styles: Settings, Interface, Folder style: Classic, Theme color, Manila, Pinchy, Blue, Red, Outline (`filelist/FolderStyle.kt`, `res/drawable/folder_*`). Folders in the list and grid; the side drawer keeps the old icons.
- Two boxes: list menu, "Two boxes" (off by default) and "Box layout": Automatic (stacked in portrait, side by side in landscape), Stacked, Side by side. `filelist/FileListActivity.kt`, `res/layout/file_list_activity.xml`. Both boxes are a full file list; copy or cut in one and paste in the other (the paste state is shared). Back goes to the box touched last. No second box while picking a file for another app. To make this work, the list screen now drives its own toolbar menu, not the activity's action bar.

## To test after the next build

- Two boxes on: rotate the phone, try all three layouts.
- Copy in one box, paste in the other. Move too.
- Back with each box in a subfolder, with files selected, with search open.
- One box: menu, search, sort, select and keyboard shortcuts still work (the menu was rewired).
- Tight list: tapping a row and its menu button is still easy enough.
- Each folder style in list and grid, light and dark.
- Gradient background and rounded font: file list, Settings, dialogs, selection bar, side drawer, both boxes. Light theme and black theme should look as before apart from the font.

## Owner requests, Dec 30, 2026 (GitHub)

"Ok. Add that." (to a Push to GitHub button), "Could it map out all my projects on GitHub so I can upload to them like drives?", "I will need updated documentation for the release.", "It would also be nice to have a location bookmarking tool in Pinchy so any storage location could be pinned.", "Can we have a new build?"

How it is built:

- `provider/github/client/` has no Android code: `GitHubApi` (REST over OkHttp) and `GitHubUploader` (one commit through the Git data API; skips unchanged files, keeps the executable bit, never forces a branch).
- `provider/github/` is a file system provider (`github://owner:repo:branch@github.com/path`). One drive per repository (`storage/GitHubDrive.kt`). The token is in `GitHubAccount` (Android Keystore), never in the drive objects.
- Copy, move and save-as into a drive are turned into one `GitHubPushJob` in `FileJobService`.
- Delete, move and rename on GitHub are refused.
- `client/` was tested on Dec 30 on the build computer against a small local stand-in for GitHub backed by real Git (34 checks passed). The Android parts have only the compiler check, and nothing was tried against github.com or on a phone.

## To test GitHub on the phone

- Make a token, connect, check the drives match your repositories.
- Browse a repository; copy one file to the phone and open it.
- Push one file to a test repository, then the same file again (should say nothing to push), then changed (should ask to replace).
- Push a folder with subfolders into a new folder.
- Paste into a drive; cut and paste into a drive (original stays).
- Change a drive's branch. Turn off data and push (should offer Retry).
- Bookmark a repository folder and the top of phone storage.

## Notes for later batches

- Batch 2: Android 12L and later can open a second window beside the first with `FLAG_ACTIVITY_LAUNCH_ADJACENT` plus `FLAG_ACTIVITY_NEW_TASK` ([Android multi-window](https://developer.android.com/develop/ui/views/layout/support-multi-window-mode)), but the phone decides the arrangement. An in-app split lets the user choose side by side or stacked.
- Batch 6: overwriting cannot guarantee erasure on flash storage ([Wei et al.](https://www.cs.fsu.edu/~awang/papers/acsac2012.pdf)). Destroying the key of an encrypted file is the stronger route, so batch 5 comes first. Do not promise "unrecoverable" for plain files.
- "Thumbnail control" (item 6) is not defined yet. Ask before building batch 3.

## Before Google Play

- All files access (`MANAGE_EXTERNAL_STORAGE`) is allowed for file managers, but needs the Permissions Declaration Form and approval ([Play policy](https://support.google.com/googleplay/android-developer/answer/10467955?hl=en)).
- The manifest also asks for `QUERY_ALL_PACKAGES` and `REQUEST_INSTALL_PACKAGES`. Check Play's current rules for both.
- `applicationId` is the placeholder `app.pinchy.files`. It cannot change after the first Play upload. The code namespace is still `me.zhanghai.android.files`.
- About screen links, privacy policy, translations, shortcut icons and the TV banner still come from Material Files.
- App icon: the dancing crab, `art/pinchy-crab-dancing.svg` (the owner's first crab, `art/pinchy-mascot.png`, is kept). `art/generate-pinchy-icons.py` makes every size. White backdrop (`launcher_icon_background`).
- GitHub sign-in by personal access token is fine for testing. Before a public release, consider GitHub's OAuth device flow so nobody has to make a token by hand.
- Each GitHub debug build is signed with that runner's own key, so a newer build may need the old one uninstalled. A stable signing key is not set up.

## Push log

- Dec 29, 2026: batch 0 (setup). Not built, not compiled.
- Dec 29, 2026: batch 1 (pinch zoom, list and grid; then text editor). Not built, not compiled.
- Dec 29, 2026: version 0.1.0-alpha.1 (code 41). Owner asked for a build; pushed to `build/0.1.0-alpha.1`.
- Dec 29, 2026: crab app icon. Sent after that build started, so it is in the next build, not 0.1.0-alpha.1.
- Dec 29, 2026 (after build): tight list rows; folder styles; two boxes. Three commits. Not built, not compiled.
- Dec 29, 2026: version 0.1.0-alpha.2 (code 42). Owner: "Just beautiful. Build that." Pushed to `build/0.1.0-alpha.2`.
- Dec 29, 2026: build 0.1.0-alpha.1 passed ([run](https://github.com/purdygeorgeedward-dev/Pinchy/actions/runs/52474943067), commit `7ec609a`). Pushed `release-0.1.0-alpha.1` at that commit. Release to post: tag `v0.1.0-alpha.1`. APK artifact expires Jan 8, 2027. Not tried on a phone.
- Dec 29, 2026: launcher icon is now the dancing crab (owner: "That is one fine crab icon. Use that."). Art in `art/pinchy-crab-dancing.svg`; the first mascot stays in `art/`. Not built; goes in the next build. 0.1.0-alpha.2 still has the first mascot icon.
- Dec 29, 2026: build 0.1.0-alpha.2 passed ([run](https://github.com/purdygeorgeedward-dev/Pinchy/actions/runs/52532551367), commit `a9455bb`). Pushed `release-0.1.0-alpha.2` at that commit. Release to post: tag `v0.1.0-alpha.2`. APK artifact expires Jan 8, 2027. Not tried on a phone.
- Dec 29, 2026: gradient background and white rounded text (owner: "what I want is that background in the file manager. Then put white Arial rounded text on it"). Gradient from `art/generate-pinchy-background.py`; font is Nunito Bold (OFL, `assets/Nunito-OFL.txt`) because Arial Rounded is Monotype's and can't ship in the app; laid over the theme in `CustomThemeHelper.applyPinchyTheme`; night mode now on by default (light theme keeps the plain background). Not built, not compiled.
- Dec 29, 2026: release doc with drawings for 0.1.0-alpha.2 ([doc](https://claude.ai/artifact/XMVqbjUSC7FFnVjNcrfLni)); handoff notes brought up to date. No code change.
- Dec 29, 2026: supertight list rows (owner: "Needs even tighter line spacing please. Supertight."), about 30dp each. Version 0.1.0-alpha.3 (code 43), with a one-time reset of a saved night mode so the gradient shows. The gradient the owner asked for is not in 0.1.0-alpha.2. Not built, not compiled.
- Dec 29, 2026: owner said "Build". First alpha.3 run failed to compile (`PinchyViewInflater.createAutoCompleteTextView` needs a nullable `AttributeSet?`); fixed and pushed to `build/0.1.0-alpha.3` again.
- Dec 29, 2026: second alpha.3 run failed to link resources (`android:textColorListItem` is not public); commented out and pushed to `build/0.1.0-alpha.3` again.
- Dec 29, 2026: build 0.1.0-alpha.3 passed ([run](https://github.com/purdygeorgeedward-dev/Pinchy/actions/runs/52579748895), commit `20951fd`). Pushed `release-0.1.0-alpha.3` at that commit. Release to post: tag `v0.1.0-alpha.3`. APK artifact expires Jan 8, 2027. Not tried on a phone.
- Dec 30, 2026: GitHub drives, Push to GitHub, drive-named bookmarks, docs. Version 0.1.0-alpha.4 (code 44). Work branch is now `claude/project-thread-7kh93q` (continues `claude/project-thread-miqkfe`). Owner asked for a build.
- Dec 30, 2026: build 0.1.0-alpha.4 passed on the first run ([run](https://github.com/purdygeorgeedward-dev/Pinchy/actions/runs/52750918017), commit `0e215f4`). Pushed `release-0.1.0-alpha.4` at that commit. Release to post: tag `v0.1.0-alpha.4`, notes in `docs/releases/v0.1.0-alpha.4.md`. APK artifact expires Jan 9, 2027. Not tried on a phone.


## Dec 30, 2026 — Alpha 4 owner visual review (Alpha 5 changes)
- Keep the cumulative Alpha 4 build plus its latest handoff note; no file operations, GitHub drives, pane handling or supplied artwork changed.
- File list: restore non-overlapping name and metadata margins, expand thumbnail area from 28dp to 42dp and actual thumbnail from 26dp to 40dp. Preserve list font size and pinch zoom.
- Grid: real square 1:1 previews, 6dp edges with consistent gutters, original asset aspect ratio, full-width two-line caption at 12sp, restrained caption zoom. Large generic icons fill their tile. Duplicate type icons stay hidden in grid only; check and file badges and per-file overflow remain on the preview, not beside the name. Verify portrait, split-pane landscape, image/folder/APK/audio rows, pinch zoom, selection, overflow and scrolling on the phone.
- Folder style chooser displays the existing icon for every option beside its name, preserves persisted values/model order and does not redraw icons.
- Background color: original gradient default, theme default, gray/blue/mauve/green/sand solid choices with paired light and dark colors. Existing night mode and black-night override remain. Non-fullscreen and immersive viewer backgrounds are untouched.
- Menus: cut outer vertical padding from 8dp to 4dp, standard small-menu item height 48dp. Preserve touch targets and actions.
- Owner authorized the Alpha 5 build. Android compile and device checks pending at the time of this push. No release published. Visual and interaction checks on device remain essential.

- Dec 30, 2026: Owner requested build after gallery/settings changes. Alpha 5 (code 45) branch build/0.1.0-alpha.5; cumulative development parent 72b84c097f86f823d12592d129bccf6cb7ebcb35.

## Dec 30, 2026 — Alpha 5 gallery pinch and list type correction

Owner's device screenshots showed filename/date text growing to the size of the list thumbnail, and a gallery limited to three columns at its smallest. Approved correction: thumbnail scaling must not enlarge list fonts; the gallery must support tiny images through a single full-width preview, with its captions sized with the tiles.

- List: retain Alpha 5's aspect-preserving 40dp base thumbnails and 42dp icon area; pinch only changes the preview, icon and badge size (0.65x–2.5x), with normal Android filename and metadata typography unaffected.
- Gallery: calculate columns from actual available pane width and a 44dp minimum cell. Pinch expands to one column, with the preview filling the available width except for the gutter. Captions, gutters, fallback icon insets and overlay controls derive from actual cell width. Very dense cells have one caption line; normal and larger cells have two. Text remains within 75–125% of its 12sp base (system font scaling preserved). Existing fit-center previews preserve aspect ratio; the duplicate text-adjacent icon is still absent. Compact overlay controls remain available.
- Independently remember list and gallery zoom so switching views cannot inherit an unsuitable scale. Existing list preference retained. Grid begins at normal zoom on upgrade; stored grid preference then persists. Text editor keeps previous zoom limits and behavior. Recalculate columns after actual pane layout/drawer/orientation changes.
- Verify: Java geometry test exercises 1,441 widths and 101 zoom steps each. Device checks: portrait list at min/max; grid both endpoints; long filename ellipsis, selected badges, overflow, tap and long press; rotate and switch pane sizes; close/reopen and change modes; original text-editor pinch, file operations, theme, artwork, and GitHub drives unchanged. Android build and device test require subsequent authorized build.

- Dec 30, 2026: gallery/list zoom fix based on exact Alpha 5 release commit f651e9dd; push `dot/pinchy-zoom-fix`, no new build or release requested.

## Dec 30, 2026 — Default background and slight folder spacing adjustment

Owner asked: default to the Android system black/white setting, not the original gradient; tighten the folder list slightly. Restore Follow system as default night mode. New System (black or white) background choice is the default, with white light and black dark surfaces, using normal theme text colors. Keep all explicit backgrounds (including the supplied gradient), Black night mode, and existing saved choices; no forced preference reset. The folder row icon area keeps its 42dp width but its base height becomes 38dp instead of 42dp (4dp / 9.5% shorter before pinch scaling), preserving the 24dp folder icon and fixed normal text. File rows retain 42dp icon area/40dp thumbnail, and the preceding full grid zoom change is intact. Recycled list holders reapply the correct height when switching folder/file. Actual row height is still content-driven for accessibility font sizes. Verify system mode on clean preferences and after switching Android light/dark, optional gradient/solid colors, scroll mixed folders/media at min/max zoom, and tap per-file menu. Source and XML checks and the preceding geometry tests passed. No APK build requested.

- Dec 30, 2026: cumulative system default and list spacing follow-up pushed on `dot/pinchy-zoom-fix`.

- Dec 30, 2026 (owner visual comparison A 42 / B 38 / C 34 / D 30dp): owner selected D, 30dp, and requested even scaling. Folder row target is 30dp at normal zoom; existing proportional zoom factor applies to the folder area and folder icon together (with content-driven height for text/accessibility). Keep normal list typography, 40dp media thumbnails, full grid zoom and system background default. No artwork or other settings changed.

- Dec 30, 2026: owner clarified file text has a separate scale; use a pinchable sample in Settings, not thumbnail zoom. **Settings → Interface → File font and text size** opens a live demo with font chooser, pinch-to-resize (75–125% in 1% steps), precision slider, Reset (100%), OK and Cancel. Draft is saved only on OK. Font and text size affect list filenames/metadata and gallery captions only; system accessibility font scaling and all other UI/text-editor typography remain intact. Pinching the browser changes thumbnail geometry, never the selected file font size. Grid line count remains width-responsive. Default rounded font retained; choices: Nunito Rounded, System Sans, Lato, Fira Sans, Source Sans 3, System Serif, System Monospace.
- Owner requested optional separators and gray bars in list view, with light-gray on white and dark-gray on black. **Settings → Interface → List style**: Plain (default), Lines (0.5dp with 1px minimum), Gray bars (alternating rows). On the default white/black background, line colors are #D6D6D6/#333333 and bands #F0F0F0/#1A1A1A; use neutral translucent paint so other custom backgrounds remain visible. Decoration is behind existing selection/ripple state and doesn't change row sizing or grid view. The supplied folder icon and font remain unchanged.
- Retained previous 30dp folder baseline, 42/40dp file media thumbnail, full-range grid, separate list/grid geometry preferences, system default background and all Alpha 5 work. Host size model 730,653 checks passed; font identity/license, XML, settings wiring and scope reviewed. Device test: pinch text demo; font previews; reset and cancel versus OK; rotate dialog; pinch gallery/list without font-size changes; reopen; switch between plain/lines/bands in both themes and verify selection, scrolling and panes. Android build pending separate approval.

- Dec 30, 2026: owner requested automatic staggered GitHub uploads with explicit batch count/current batch status. 50 changed files per staging group, sequential writes with >=1.1 seconds between completed write and next write, shared process-wide rolling 450 writes/hour limit, server-directed cooldown and 60s exponential fallback with retry ceiling, interruption-aware and countdown notification. All files still go into a single final commit and branch fast-forward (existing empty repo first-file exception). Unchanged/duplicates skipped; no force push, automatic deletion, token changes or new graphics. `GitHubRequestPacerTest` exercises 1,000 fake-clock writes, rolling budget, primary/secondary delays, cancellation, shared wait and batch boundaries (2,866 host assertions). Source/notification wiring checked. Verify actual Android upload with a small branch and then 101+ new test files; cancel during cooldown; check progress and one final commit, no unrelated changes. No new APK build requested.

- Dec 30, 2026: owner asked to include file count with the batch report. Each batch now shows its actual file count, e.g. “Sending batch 1 of 3 (50 files)” and “Sending batch 3 of 3 (20 files)” for 120 files, with singular form for one file. Pacing and one-commit semantics unchanged.

- Dec 30, 2026. Supersedes the 50-file staging policy. Publish up to 10 changed files per commit. Verify branch head before proceeding. An empty repository still requires one initial file. Retry scans skip identical files. Test 21 changed files with an interrupted second batch and confirm the first ten remain published, then retry and check 10 + 1 remaining. Keep existing write pacing.

- Dec 30, 2026. Owner requested Alpha 6 (46) build and prerelease. Check APK signature and version before publishing. Device verification pending.

- Dec 30, 2026. Gray bars now shade rows 1–2, 5–6 and so on by adapter position at 8/255 black or 15/255 white. Check while scrolling on light and dark backgrounds. Lines and grid unchanged.
