package dev.dreer.app.platform

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import dev.dreer.app.R
import dev.dreer.app.VmDisplayActivity
import dev.dreer.app.data.Vm
import dev.dreer.app.widget.VmWidgetProvider

/** Asks the launcher to pin a shortcut that opens [vm]. Returns false if the launcher does not support it. */
fun pinVmShortcut(context: Context, vm: Vm): Boolean {
    val shortcuts = context.getSystemService(ShortcutManager::class.java) ?: return false
    if (!shortcuts.isRequestPinShortcutSupported) return false
    val intent = Intent(context, VmDisplayActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .putExtra(VmDisplayActivity.EXTRA_VM_ID, vm.id)
    val info = ShortcutInfo.Builder(context, "vm-${vm.id}")
        .setShortLabel(vm.name)
        .setLongLabel("Open ${vm.name}")
        .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
        .setIntent(intent)
        .build()
    return shortcuts.requestPinShortcut(info, null)
}

/** Stub: asks the launcher to pin the Dreer AppWidget. Per-VM binding comes later. */
fun pinVmWidget(context: Context): Boolean {
    val widgets = context.getSystemService(AppWidgetManager::class.java) ?: return false
    if (!widgets.isRequestPinAppWidgetSupported) return false
    return widgets.requestPinAppWidget(ComponentName(context, VmWidgetProvider::class.java), null, null)
}
