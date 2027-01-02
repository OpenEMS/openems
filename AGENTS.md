# AGENTS.md

## Project Overview

OpenEMS (FEMS) is a modular energy management system:

- **Edge** (`io.openems.edge.*`) runs on site, controls devices, executes energy logic and runs mostly on low-power computers (1gb ram, 2 cores, 4gb disk).
- **Backend** (`io.openems.backend.*`) aggregates, monitors, and supports remote control.
- **UI** (`ui/`) is the Angular/Ionic frontend for real-time monitoring.

Main stacks: Java 25, Gradle, OSGi/bnd workspace, JUnit 6 (Jupiter), Angular/Ionic.

## Working Style

- Prefer small, focused diffs. Formatting changes to files you touch are not considered unrelated churn: run the project's formatter on every file you change (see `ui/AGENTS.md` for the UI), even if it reformats pre-existing lines in those files.
- Java files must match Eclipse "Source > Format" + "Organize Imports" (JDT default profile). See `.github/skills/oe-java-format/SKILL.md`.
- Prefer self-explanatory code with clear names and simple structure. Add comments only when they explain non-obvious intent, constraints, or tradeoffs. Comments should be only in English.
- Preserve existing behavior unless a change is explicitly requested.
- Follow nearby code and existing FEMS/OpenEMS utilities, modules, helper APIs, and configuration patterns before adding abstractions.
- Use the existing Utils classes where possible (e.g. `io.openems.common.utils.*` like `JsonUtils`, `TextProvider`, `ReflectionUtils`, or `io.openems.edge.common.channel.ChannelUtils`) instead of hand-rolled helpers; this applies to production code and tests.
- Run the narrowest relevant validation for the changed area.
- Do not bump dependencies, wrappers, plugins, or introduce new frameworks unless explicitly requested.
- `cnf/pom.xml` is the allowlist of all Maven dependencies: the BndPomRepository in `cnf/build.bnd` runs with `transitive=false`, so only artifacts declared there are resolvable. Declare every dependency actually used in compile, test or runtime explicitly (skip `optional` and `provided` scopes), at most one version per `groupId:artifactId` (bnd collapses duplicate declarations, last one wins). Bundle `bnd.bnd` references are version-free and follow the version declared here automatically; do not add version pins to bnd files. Verify with the app resolve tasks (e.g. `.\gradlew.bat :io.openems.backend.application:resolve.BackendApp`) and `.\gradlew.bat verifyPomSbom`, which fails the build if resolved dependencies and declarations do not match exactly (undeclared usage or unused declarations; entries whose pom.xml comment contains `verifyPomSbom: exempt` are excluded from the unused check).

## Git

- Work on a feature branch named `feature/<short-topic>` (e.g. `feature/kebab-case`). The only allowed exceptions are `dependabot/*` and `release/*` branches.
- Never create a Git commit without asking the user first. Leave changes uncommitted for review; commit only after the user explicitly confirms (or asks you to commit).

## Java / Edge / Backend

- Bundles are top-level directories. Components use OSGi annotations such as `@Component`, `@Activate`, `@Reference`, `@Designate`, and config via `@ObjectClassDefinition`.
- Respect OSGi Declarative Services semantics: check `@Reference` cardinality and policy (`MANDATORY` vs. `OPTIONAL`, `STATIC` vs. `DYNAMIC`) and lifecycle guarantees (`@Activate` runs before service registration; instances are discarded after `@Deactivate`). Do not add defensive null-checks, fallbacks, or `volatile` for guaranteed references or `@Activate`-initialized fields, and in `@Deactivate` release resources/callbacks without nulling fields.
- When adding or changing component `@ObjectClassDefinition` properties that non-ADMIN users (e.g. OWNER/INSTALLER) edit via `updateComponentConfig` from the UI, also update the allowlist in `ComponentConfigGuard.UPDATABLE_PROPERTIES` (`io.openems.edge.common`).
- Device capabilities are expressed through natures like `ManagedSymmetricEss`, `ElectricityMeter`, and `EssDcCharger`.
- Implementation classes must explicitly list all parent interfaces of child natures; otherwise OpenEMS nature detection does not work.
- Channels are the main runtime data exchange mechanism; prefer existing typed `ChannelId` patterns and static imports for channel IDs/constants. Only introduce new channels when genuinely needed for runtime, UI, or persistence APIs; avoid duplicating structured domain models into channels or leaving debug/test channels behind.
- Prefer `ChannelUtils.setValue(component, ChannelId, value)` (and the matching `ChannelUtils` variants) over generated `_set...()` methods or direct `channel.setNextValue()` calls.
- For logging conventions (ContextLogger via `getComponentLogger`, log field placement, message format, argument wrapping) see `.github/skills/oe-logging/SKILL.md`.
- Edge logic is cycle/event driven via `EdgeEventConstants` topics. For controller changes, consider scheduler order, channel interactions, ESS/grid/PV/load energy flow, and production debugging.
- For `HybridEss`, `ActivePower` includes DC-PV production while `DcDischargePower` is battery-only power: convert DC battery setpoints to AC by adding DC-PV surplus (`max(0, activePower - dcDischargePower) + dcSetPoint`), and read `DcDischargePower` (not `ActivePower`) when displaying battery power.
- Modbus devices should use the existing `io.openems.edge.bridge.modbus` protocol/register mapping patterns.
- Checkstyle is enforced via `cnf/checkstyle.xml` with zero warnings.
- Add new bundles/components only when explicitly required; follow the closest existing bundle structure.
- Useful Java entry point bundles: `io.openems.edge.controller.ess.balancing`, `io.openems.edge.evse.chargepoint.keba`, and `io.openems.edge.evse.chargepoint.mennekes`; inspect matching `Config.java`, `*Impl.java`, and `*Test.java` files before copying patterns.

## UI

- For Angular/Ionic work under `ui/`, also follow `ui/AGENTS.md`.

## Tests

Use JUnit 6 (Jupiter) for all Java tests. Use dedicated skills for detailed test-writing patterns:

- `.github/skills/oe-junit/SKILL.md` for Java Edge/Backend tests.
- `.github/skills/oe-ui-test/SKILL.md` for Angular/Ionic UI tests.

## Reviews

- Use `.github/skills/oe-review/SKILL.md` for code review tasks (base review process plus the language guides `JAVA.md` and `TYPESCRIPT.md`).

## Validation

- Java: use the Gradle wrapper and prefer single-bundle tasks, for example `.\gradlew.bat :bundle.name:test` and `.\gradlew.bat :bundle.name:checkstyleMain` on Windows PowerShell.
- Java pre-PR checks: `.\gradlew.bat checkstyleAll`; use `.\gradlew.bat buildEdge` or `.\gradlew.bat buildBackend` when shared APIs/interfaces or app assembly/resolve behavior are affected. Run `.\gradlew.bat verifyPomSbom` after changing dependencies; it fails the build on any undeclared usage or unused declaration.
- App `.bndrun` files (`EdgeApp`, `BackendApp`, `BackendEdgeApp`) must keep their `buildpath`-style lists (`-runrequires`, `-runbundles`) sorted (`LC_ALL=C`, by bundle name). `tools/prepare-commit.sh` re-sorts and re-resolves them; after running a `resolve.*` task directly, check `git diff` for entries appended out of order and re-sort them.
- Avoid blocking long-running/watch commands unless explicitly requested.
