package dev.dreer.app.data

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

interface VmRepository {
    val vms: StateFlow<List<Vm>>
    val groups: StateFlow<List<VmGroup>>

    fun getVm(id: String): Vm?
    fun upsertVm(vm: Vm)
    fun setRunning(id: String, running: Boolean)
    fun moveVm(vmId: String, groupId: String?)
    fun createGroup(name: String): VmGroup
    fun renameGroup(groupId: String, name: String)
}

class InMemoryVmRepository(seed: Boolean = true) : VmRepository {
    private val _vms = MutableStateFlow<List<Vm>>(emptyList())
    private val _groups = MutableStateFlow<List<VmGroup>>(emptyList())
    override val vms: StateFlow<List<Vm>> = _vms.asStateFlow()
    override val groups: StateFlow<List<VmGroup>> = _groups.asStateFlow()

    init {
        if (seed) {
            val work = createGroup("Work")
            upsertVm(Vm("vm-1", "Dev sandbox", 14, gapps = true, root = false, groupId = work.id))
            upsertVm(Vm("vm-2", "Legacy testing", 9, gapps = false, root = true))
        }
    }

    override fun getVm(id: String): Vm? = _vms.value.firstOrNull { it.id == id }

    override fun upsertVm(vm: Vm) {
        _vms.update { list ->
            if (list.any { it.id == vm.id }) list.map { if (it.id == vm.id) vm else it } else list + vm
        }
    }

    override fun setRunning(id: String, running: Boolean) {
        _vms.update { list -> list.map { if (it.id == id) it.copy(running = running) else it } }
    }

    override fun moveVm(vmId: String, groupId: String?) {
        _vms.update { list -> list.map { if (it.id == vmId) it.copy(groupId = groupId) else it } }
    }

    override fun createGroup(name: String): VmGroup {
        val group = VmGroup(UUID.randomUUID().toString(), name.trim())
        _groups.update { it + group }
        return group
    }

    override fun renameGroup(groupId: String, name: String) {
        _groups.update { list -> list.map { if (it.id == groupId) it.copy(name = name.trim()) else it } }
    }
}
