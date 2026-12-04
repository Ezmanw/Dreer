package dev.dreer.app.ui.vms

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dreer.app.R
import dev.dreer.app.VmDisplayActivity
import dev.dreer.app.data.AppState
import dev.dreer.app.data.Vm
import dev.dreer.app.data.VmGroup
import dev.dreer.app.ui.ToggleItem
import dev.dreer.app.platform.pinVmShortcut
import dev.dreer.app.platform.pinVmWidget
import java.util.UUID
import kotlin.math.roundToInt

private const val UNGROUPED_KEY = "__ungrouped__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VmsScreen() {
    val context = LocalContext.current
    val repo = AppState.vmRepository
    val vms by repo.vms.collectAsStateWithLifecycle()
    val groups by repo.groups.collectAsStateWithLifecycle()
    val collapsed = remember { mutableStateListOf<String>() }

    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Vm?>(null) }
    var moving by remember { mutableStateOf<Vm?>(null) }
    var creatingGroup by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<VmGroup?>(null) }

    fun toggle(key: String) {
        if (key in collapsed) collapsed.remove(key) else collapsed.add(key)
    }

    val renderCard: @Composable (Vm) -> Unit = { vm ->
        fun openDisplay() = context.startActivity(
            android.content.Intent(context, VmDisplayActivity::class.java)
                .putExtra(VmDisplayActivity.EXTRA_VM_ID, vm.id),
        )
        VmCard(
            vm = vm,
            onStartStop = {
                if (vm.running) {
                    AppState.controller.stop(vm)
                } else {
                    AppState.controller.startAsync(
                        vm,
                        onStarted = { openDisplay() },
                        onError = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() },
                    )
                }
            },
            onOpen = { openDisplay() },
            onPip = {
                context.startActivity(
                    android.content.Intent(context, VmDisplayActivity::class.java)
                        .putExtra(VmDisplayActivity.EXTRA_VM_ID, vm.id)
                        .putExtra(VmDisplayActivity.EXTRA_START_IN_PIP, true)
                )
            },
            onEdit = { editing = vm },
            onMove = { moving = vm },
            onPinShortcut = {
                if (!pinVmShortcut(context, vm)) toast(context, "Launcher does not support pinned shortcuts")
            },
            onPinWidget = {
                if (!pinVmWidget(context)) toast(context, "Launcher does not support pinned widgets")
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_vms)) },
                actions = {
                    IconButton(onClick = { creatingGroup = true }) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = stringResource(R.string.new_group))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.create_vm))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (vms.isEmpty()) {
                item(key = "empty") {
                    Text("No VMs yet. Tap + to create one.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            groups.forEach { group ->
                vmSection(
                    key = group.id,
                    title = group.name,
                    members = vms.filter { it.groupId == group.id },
                    collapsed = group.id in collapsed,
                    onToggle = { toggle(group.id) },
                    onRename = { renamingGroup = group },
                    card = renderCard,
                )
            }
            val ungrouped = vms.filter { vm -> groups.none { it.id == vm.groupId } }
            if (ungrouped.isNotEmpty()) {
                vmSection(
                    key = UNGROUPED_KEY,
                    title = "Ungrouped",
                    members = ungrouped,
                    collapsed = UNGROUPED_KEY in collapsed,
                    onToggle = { toggle(UNGROUPED_KEY) },
                    onRename = null,
                    card = renderCard,
                )
            }
        }
    }

    if (showCreate || editing != null) {
        VmEditDialog(
            initial = editing,
            onDismiss = {
                showCreate = false
                editing = null
            },
            onSave = { vm ->
                repo.upsertVm(vm)
                showCreate = false
                editing = null
            },
        )
    }

    moving?.let { vm ->
        MoveDialog(
            groups = groups,
            current = vm.groupId,
            onDismiss = { moving = null },
            onPick = { groupId ->
                repo.moveVm(vm.id, groupId)
                moving = null
            },
        )
    }

    if (creatingGroup) {
        GroupNameDialog(
            title = stringResource(R.string.new_group),
            initial = "",
            onDismiss = { creatingGroup = false },
            onConfirm = { name ->
                repo.createGroup(name)
                creatingGroup = false
            },
        )
    }

    renamingGroup?.let { group ->
        GroupNameDialog(
            title = stringResource(R.string.rename_group),
            initial = group.name,
            onDismiss = { renamingGroup = null },
            onConfirm = { name ->
                repo.renameGroup(group.id, name)
                renamingGroup = null
            },
        )
    }
}

private fun LazyListScope.vmSection(
    key: String,
    title: String,
    members: List<Vm>,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onRename: (() -> Unit)?,
    card: @Composable (Vm) -> Unit,
) {
    item(key = "header-$key") {
        GroupHeader(
            title = title,
            count = members.size,
            expanded = !collapsed,
            onToggle = onToggle,
            onRename = onRename,
        )
    }
    if (!collapsed) {
        items(members, key = { it.id }) { vm -> card(vm) }
    }
}

@Composable
private fun GroupHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRename: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(
            "$title ($count)",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        if (onRename != null) {
            IconButton(onClick = onRename) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.rename_group))
            }
        }
    }
}

@Composable
private fun VmCard(
    vm: Vm,
    onStartStop: () -> Unit,
    onOpen: () -> Unit,
    onPip: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onPinShortcut: () -> Unit,
    onPinWidget: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val details = buildList {
        add("Android ${vm.androidApiLevel}")
        if (vm.gapps) add("GApps")
        if (vm.root) add("Root")
    }.joinToString(" · ")

    ElevatedCard(onClick = onOpen, enabled = vm.running, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(vm.name, style = MaterialTheme.typography.titleMedium)
                    Text(details, style = MaterialTheme.typography.bodySmall)
                    Text(
                        when {
                            vm.booting -> "Starting… tap to watch"
                            vm.running -> "Running · tap to open"
                            else -> "Stopped"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (vm.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = { Text("Move to group") },
                            leadingIcon = { Icon(Icons.Filled.DriveFileMove, contentDescription = null) },
                            onClick = { menuOpen = false; onMove() },
                        )
                        DropdownMenuItem(
                            text = { Text("Pin shortcut") },
                            leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                            onClick = { menuOpen = false; onPinShortcut() },
                        )
                        DropdownMenuItem(
                            text = { Text("Pin widget") },
                            leadingIcon = { Icon(Icons.Filled.Widgets, contentDescription = null) },
                            onClick = { menuOpen = false; onPinWidget() },
                        )
                    }
                }
            }
            if (vm.booting) {
                androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = onStartStop) {
                    Icon(if (vm.running) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (vm.running) "Stop" else "Start")
                }
                OutlinedButton(onClick = onPip) {
                    Icon(Icons.Filled.PictureInPicture, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("PiP")
                }
            }
        }
    }
}

@Composable
private fun VmEditDialog(initial: Vm?, onDismiss: () -> Unit, onSave: (Vm) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var release by remember { mutableFloatStateOf((initial?.androidApiLevel ?: 14).toFloat()) }
    var gapps by remember { mutableStateOf(initial?.gapps ?: AppState.settings.value.defaultGapps) }
    var root by remember { mutableStateOf(initial?.root ?: AppState.settings.value.kernelRoot) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New VM" else "Edit VM") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Android ${release.roundToInt()}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Slider(
                    value = release,
                    onValueChange = { release = it },
                    valueRange = 2f..17f,
                    steps = 14,
                )
                ToggleItem("GApps", null, gapps) { gapps = it }
                ToggleItem("Root", null, root) { root = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        Vm(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            name = name.trim(),
                            androidApiLevel = release.roundToInt(),
                            gapps = gapps,
                            root = root,
                            groupId = initial?.groupId,
                            running = initial?.running ?: false,
                        )
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MoveDialog(
    groups: List<VmGroup>,
    current: String?,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to group") },
        text = {
            Column {
                (listOf<VmGroup?>(null) + groups).forEach { group ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onPick(group?.id) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = group?.id == current, onClick = { onPick(group?.id) })
                        Spacer(Modifier.width(8.dp))
                        Text(group?.name ?: "Ungrouped")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun GroupNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim()) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun toast(context: android.content.Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
