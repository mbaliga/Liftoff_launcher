package com.bos.sphere.ui

import android.content.Context
import com.bos.sphere.core.data.StateService
import com.bos.sphere.feature.dock.WorkspaceRepository
import com.bos.sphere.feature.grid.LauncherInput

/**
 * CFG-02: after a state import or restore, the parts that keep their own in-memory copy re-read what the import wrote: the
 * dock stream's workspace manager, the folders, shortcuts, links and widgets of the home, the chosen icons, the keyboard shortcut registry, the Comms options, icon colours and theming (wave 58). Everything else reads its preference file when the
 * activity is recreated.
 */
fun reloadAfterStateChange(context: Context) {
    runCatching { WorkspaceRepository.get(context).reload() }
    // After the workspaces: the home's group tiles follow the saved groups, so the groups of the file have to be there first.
    runCatching { com.bos.sphere.core.catalog.HomeExtrasStore.get(context).reload() }
    runCatching { com.bos.sphere.OverrideStoreHolder.get(context).reload() }
    runCatching { com.bos.sphere.core.data.PuckActionsStore.get(context).reload() }
    runCatching { LauncherInput.registry.import(StateService.get(context).keyboardOverrides()) }
    // Wave 58 (CFG-60): the Comms options, per-app icon colours and the theming file are exported too; their in-memory copies re-read the files.
    runCatching { CommsOptions.init(context) }
    runCatching { com.bos.sphere.core.data.LauncherStores.get(context).iconColors.reload() }
    runCatching { com.bos.sphere.core.design.ThemingStore.reload() }
}
