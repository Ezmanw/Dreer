package dev.dreer.core

/**
 * How guest CPU instructions are executed.
 *
 * - [KVM]: Linux KVM on the host kernel. Same-architecture guests only, hardware speed.
 * - [AVF]: Android Virtualization Framework (protected KVM with crosvm). ARM64 guests on supported hosts.
 * - [TCG]: QEMU software translation. Works for any guest architecture, but slow.
 */
enum class AccelMode { KVM, AVF, TCG }
