# AGENTS.md

## UI Scope

This directory contains the Angular/Ionic frontend for OpenEMS/FEMS.

## Structure

- Application code lives under `src/app/`.
- Shared frontend code belongs under `src/app/shared/`, including shared components, services, pipes, utilities, JSON-RPC types, and common infrastructure.
- Theme-specific branding, assets, styles, icons, and environment files belong under `src/themes/`.
- `angular.json` is the source of truth for build/serve configurations and file replacements.

## Conventions

- Follow `.editorconfig` and `eslint.config.mjs`.
- Use Angular control-flow syntax (`@if`, `@for`, `@switch`) in templates; do not add new `*ngIf`, `*ngFor`, or `*ngSwitch` structural directives.
- When using `@switch` on a union-typed value, always terminate with `@default never;` instead of `@default { ... }`. This enables Angular's compile-time exhaustiveness checking: if the union type is later extended, the build fails until all new values are handled. The switched expression must be a simple property/signal reference (not a computed expression) for type narrowing to work.
- For new components, `changeDetection: ChangeDetectionStrategy.OnPush` is recommended (with signals/inputs driving template updates).
- Format every file you change with Prettier (`npx prettier --write <file>`); changed files must be Prettier-clean (`npx prettier --check <file>`), even if that reformats pre-existing lines in the file.
- Do not leave obsolete whitespace immediately inside element tags in templates: write `>{{ value }}</ion-text>` not `> {{ value }} </ion-text>`. Prettier preserves these spaces when collapsing multi-line content to one line, so clean them up manually. Exception: whitespace _between_ inline elements (e.g. `{{ factory.name }} <small>...</small>`) is intentional and must be kept.
- New TypeScript and template code must be written so it compiles cleanly under Angular's `strictTemplates` template type checking and under the `typescript-strict-plugin` strict mode. `strictTemplates` is currently disabled globally in `tsconfig.json` for legacy files — do not rely on that; do not add or widen `// @ts-strict-ignore` scopes to make new code compile.
- Never use `any`; use concrete types, generics, or `unknown` with type narrowing instead.
- Never use `undefined` for variables, class fields, signals, or inputs (e.g. avoid `let value: Foo;`, `payloadFactory?: EvsePayloadFactory;`, `input<Edge | undefined>(undefined)`, or `T | undefined`). Always initialize explicitly, and use `T | null = null` (or `input<T | null>(null)`) only when an absent value is genuinely part of the state.
- Keep member scope as small as possible: default to `private`. Members referenced only from the component's own template stay `private` — Angular templates can access private members, so do not widen visibility for the template's sake. Enforce this for existing members in files you touch.
- Prefer Angular signal APIs (`input()`, `input.required()`, `output()`) over `@Input()`/`@Output()` decorators in new or touched components.
- Prefer Ionic utility classes (`ion-margin-*`, `ion-padding-*`, `ion-text-*`, e.g. via `componentWrapperCssClass`) and standard Ionic grid attributes (`<ion-col size="6">`) over custom CSS/inline styles or overriding `ion-row` with `display: grid`.
- Use `ChangeDetectionStrategy.OnPush` for new signal-driven components (including `AbstractFormlyComponent` subclasses whose templates only bind `form()`/`fields()`).
- Prefer explicit boolean/string comparisons (`=== true`, `=== false`, `!== ""`) over truthy/falsy coercion, use `= []` or `null` instead of `undefined` for collection parameters, and prefer early-return guard clauses (`if (control == null) { return; }`) over optional-chaining calls (`control?.setValue(...)`).
- Avoid `try / catch` for expected Promise rejections or JSON parsing: handle Promise errors with `.then().catch().finally()`, use `JsonUtils.safeJsonParse` for JSON parsing, and use `date-fns` (`add`, `isValid`, etc.) instead of manual `Date` arithmetic.
- Prefer `EdgeConfig` helpers (`getEnabledComponentsByFactory`, `getFirstEnabledComponentByFactory`, `getEnabledComponentsImplementingNature`, `hasComponentNature`) over manual `.filter((c) => c.isEnabled)` or `getNatureIdsByFactoryId(...).includes(...)`.
- Reuse `JsCalendar.Utils` and `TaskService` (`src/app/shared/components/schedule/`) for JsCalendar date/duration formatting and task RPCs instead of hand-rolled helpers.
- Reuse existing shared components, services, pipes, and utilities before adding new abstractions or duplicating inline logic.
- Use `MetaComponent` (with typed getters/string unions) for `_meta` properties instead of raw `config.getComponentSafely("_meta")` lookups.
- Use `FormUtils.findFormControlSafely(formGroup, controlName)` instead of `formGroup.get(controlName)`.
- Do not use `Utils.CONVERT_WATT_TO_KILOWATT` for bidirectional power values (e.g. battery charge/discharge): it clamps negative values to `"0 kW"`. Use `Converter.POSITIVE_POWER_IN_KILO_WATT` instead.
- Pass translation key literals directly to `translate.instant("...")` at the definition site (not via string maps/variables) so i18n Ally detects them.
- Never use `delete` to remove object properties; rebuild the object instead (e.g. `Object.fromEntries(Object.entries(obj).filter(...))`).
- Keep theme-specific behavior and branding in the relevant theme directory instead of hardcoding it in generic application code.
- Update the UI's translation files (`src/assets/i18n/` and every module-local `i18n/` directory) whenever user-facing text changes, and add every new translation key to all language files there (cs, de, en, es, fr, ja, lt, nl, sv) — missing keys silently fall back to English. Remove keys that are no longer used. Avoid OEM-specific texts (FENECON, FEMS, branding, GTC/AGB, law texts, internal links) in these files; prefer generic texts there — themes and OEM overlays are the place for them. Factual mentions (e.g. the OpenEMS project history) are allowed.
- When changing backend or Edge connectivity behavior, inspect the relevant environment files under `src/themes/*/environments/` and the matching configuration in `angular.json`.
- Document JSON-RPC Request/Response shapes with a fenced ` ```json ` code block in the class/namespace JSDoc (see `src/app/shared/jsonrpc/request/*.ts`), not `@typedef` or `<pre>`/HTML tags: `@typedef` is meant for real type aliases, not JSON examples, and `prettier-plugin-jsdoc` collapses `<p>`/`<pre>` onto the preceding line and destroys the example's formatting.
- For editable component Properties via `updateComponentConfig`, the allowlist `ComponentConfigGuard.UPDATABLE_PROPERTIES` (`io.openems.edge.common`) has to be updated as well.
- UI updates roll out immediately to all users, while Edge backend changes only apply once an Edge is updated. Whenever a new UI feature depends on new Edge backend channels, RPCs, or task payloads, gate it with `edge.isVersionAtLeast(...)` and ask the developer if unsure whether a version check and which minimum version is required. Note that `compareVersions("YYYY.MM.P-SNAPSHOT", "YYYY.MM.P")` returns `-1`, so a single check `edge.isVersionAtLeast("YYYY.MM.P-SNAPSHOT")` is needed if `-SNAPSHOT` builds must be included (and already covers `YYYY.MM.P` as well).

## Tests

Use `.github/skills/oe-ui-test/SKILL.md` for detailed Angular/Ionic test-writing patterns.

- Reuse existing `DummyConfig.Factory.*` and `DummyConfig.Component.*` fixtures instead of duplicating component/factory definitions, and place unit tests in the spec file of the class/method under test (e.g. `EdgeConfig` methods in `edgeconfig.spec.ts`).

## Validation

- Run commands from `ui/`.
- Prefer non-watch tests: `npm test -- --watch=false --browsers=ChromeHeadlessCI`.
- Run lint with `npm run lint`.
