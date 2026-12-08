# pagesOff (wave 86): deleting the only page actually turns Pages off

Source: owner request, verbatim: "I still cant delete the first page to the right of the glance home. Id like to have an
option to turn that off altogether."

## What was there

The generic multi-page grid/scroll system (`pages: List<HomePage>`, `HomeLayoutMath`/`HomePageOps` in `core-data/HomeModel.kt`)
has deliberately (wave 30, "pagesExplicit") never let `delete` remove the sole remaining page outright: `deletePage` on a
single-page layout just empties it in place, leaving Pages still on with one blank page, so there was never a way to make the
page actually go away from the delete flow itself. The piece the owner actually wanted - "Glance is the whole home, no extra
pages at all" - already existed and was already fully implemented: `HomePages.Off` (`HomeOrder.kt:66 hasPagesStop(glanceOn,
mode)` returns `false` exactly when `glanceOn=true && mode=Off`). It was reachable only from the "Pages" picker row in
Settings, never from deleting the one page you have.

## Decision: deleting the last page sets `homePages = Off`, not just "empty it"

No new architecture: `deleteNow`/`finishDeletePage` now check, right before deleting, whether this is the one remaining page
(`pages.size == 1 && prefs.glanceEnabled && prefs.homePages != HomePages.Off`) and if so flip `homePages` to `Off` in the same
action, rather than leaving a blank page behind:

```kotlin
val turnsPagesOff = pages.size == 1 && prefs.glanceEnabled && prefs.homePages != HomePages.Off
val previousHomePages = prefs.homePages
deletePageNow(i, pages, layout, preserve, appsByKey, homeItems, stores)
if (turnsPagesOff) stores.prefs.update { it.copy(homePages = HomePages.Off) }
```

Applied identically at all three places a page can be deleted: the page editor (`EditCardWiring.kt`'s `deleteNow`), the
Settings page list, and the home screen's own quick menu (both in `HomeScreen.kt`'s `finishDeletePage`/`requestDeletePage`).
The confirm dialog (`PageDeleteConfirm`) gained a `turnsPagesOff: Boolean` parameter so, when this is the one remaining page,
it says so up front ("It's the only page, so Pages will turn off too.") instead of silently changing a setting the owner
didn't ask to change in that moment.

Undo restores both halves: the notice reads "Pages turned off" (instead of "Page deleted"/"Page emptied") and its `onUndo`
restores the previous `homePages` value alongside the usual layout undo.

## Not done

- No new "turn Pages off" entry point was added anywhere else; `HomePages.Off` was already reachable from the Settings
  "Pages" picker, and this change only makes the delete-the-last-page flow land there too instead of leaving a blank page.
- No device verification; this is JVM/Robolectric-test-level only.
