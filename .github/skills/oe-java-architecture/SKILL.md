---
name: oe-java-architecture
description: Use when creating or modifying Java Edge/Backend bundles, components, natures or channels in the OpenEMS OSGi/bnd workspace, for bundle and component naming and for signal-versus-device nature design.
---

# OpenEMS Java Architecture Skill

Use this skill when designing or reviewing Java Edge/Backend bundles and components: bundle and component naming, and the distinction between signal natures and device natures.

## Bundle Naming

Bundle names follow `io.openems.edge.<domain>.<qualifier>`:

- `.api` = nature contract: interfaces, Channel-Ids, test dummies (e.g. `io.openems.edge.thermometer.api`).
- `.<vendor-or-protocol>` = hardware driver (e.g. `io.openems.edge.onewire.thermometer`).
- `.core` = activatable components of the domain without own hardware (e.g. `io.openems.edge.thermometer.core`).

Avoid meaningless qualifiers like `.channel` and misleading ones like `.virtual`: a "virtual" meter (e.g. `io.openems.edge.meter.virtual`) is a synthetic entity that does not physically exist, while a wrapper component exposes a real, physically existing measurement.

Component names lead with the nature, then the function, e.g. "Thermometer from Channel" with factory-pid `Thermometer.FromChannel`.

## Signal Natures versus Device Natures

- **Signal nature**: one channel with a typed getter, e.g. `Thermometer` (TEMPERATURE), `AnalogOutput`. Signal natures are the type-safe currency for `@Reference`s — no runtime checking of `ChannelAddress` strings.
- **Device nature**: many or dynamic channels, e.g. `DigitalInput`/`DigitalOutput` (empty ChannelId enum plus dynamic channel arrays), `ElectricityMeter` (many channels).

Rules:

- A device that only provides one signal (e.g. `OneWire.Thermometer`) implements the signal nature directly — no wrapper needed.
- A wrapper component in the domain's `.core` bundle exposes any other component's channel as a signal-nature component ("<Nature> from Channel", e.g. `io.openems.edge.thermometer.core`). This provides real nature/type-safety via `@Reference` instead of runtime-checked channel addresses, and each mapped signal can carry its own component `Alias`.
- Wrapper copies must be instant: subscribe to the source channel's Update-Listener (`Channel.onUpdate`) and apply the own channel's process image in the callback (`ChannelUtils.setValue` plus `nextProcessImage()` when the value changed). Never copy by polling in the cycle event — consumers would see the source value one cycle late.
- The cycle event handler of a wrapper should only keep the listener subscription in sync with the configured source channel (e.g. late-appearing or restarted source components).
- Write-forwarding (e.g. for relay outputs) is out of scope for a read wrapper, but the design must allow it.
