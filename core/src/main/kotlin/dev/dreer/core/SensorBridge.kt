package dev.dreer.core

/** Host sensors and devices that can be forwarded into a guest. */
enum class SensorKind { ACCELEROMETER, GYROSCOPE, MAGNETOMETER, LIGHT, PROXIMITY, GPS, CAMERA, MICROPHONE }

/**
 * One reading from a host sensor, ready for the guest.
 *
 * [values] holds the sensor's components in the order Android's SensorEvent uses,
 * or latitude, longitude and altitude for GPS. Camera and microphone data do not
 * fit this shape and need their own stream API, which is not part of this stub.
 */
data class SensorSample(
    val kind: SensorKind,
    val timestampNanos: Long,
    val values: List<Double>,
)

/** Forwards host sensor data into a running guest. */
interface SensorBridge {
    /** Kinds the host can actually read. */
    fun hostSupported(): Set<SensorKind>

    /** Starts forwarding [requested] kinds into [vm]. Kinds the host cannot provide are ignored. */
    fun attach(vm: VmHandle, requested: Set<SensorKind>)

    fun detach(vm: VmHandle)
}

/** Bridge that forwards nothing. Used until the native forwarding path exists. */
class StubSensorBridge : SensorBridge {
    override fun hostSupported(): Set<SensorKind> = emptySet()

    override fun attach(vm: VmHandle, requested: Set<SensorKind>) = Unit

    override fun detach(vm: VmHandle) = Unit
}
