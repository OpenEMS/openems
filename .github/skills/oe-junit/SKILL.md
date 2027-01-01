---
name: oe-junit
description: Use when writing or fixing Java tests in the OpenEMS OSGi/bnd workspace, based on JUnit 6 (Jupiter).
---

# OpenEMS Java Test Skill

Use this skill when writing or fixing Java Edge/Backend tests.

## Test Scope

- Test the use case and its observable behavior, not every method, branch, or implementation detail.
- Prefer the highest practical component-level entry point.
- Do not test private methods or small internal helpers directly.
- Cover the reported behavior together with meaningful boundaries.
- Do not add unrelated robustness scenarios unless they are explicitly requested.
- One test should normally represent one use case or behavioral rule.
- Multiple assertions are fine when they describe one use-case result.

Before implementing, briefly summarize the planned test cases.

Ask the developer only when:

- the expected behavior or scope is unclear
- additional edge cases would broaden the requested scope

For small and clear changes, continue without waiting for confirmation.

## Existing Tests and Parameterization

- Inspect existing tests before adding new ones.
- Extend an existing test when it already covers the same use case.
- Avoid duplicate coverage.
- Prefer parameterized tests when cases use the same setup and assertions and differ only in input and expected output.
- Keep separate tests when cases represent different behavior or would be harder to understand when parameterized.

## Framework Choice

- Use JUnit 6 (Jupiter) for all Java tests.
- Test classes and methods are package-private; use static imports for assertions.
- Do not add unnecessary test dependencies.

## OpenEMS Test Patterns

- Prefer existing OpenEMS test infrastructure over custom fixtures or test harnesses.
- Use `ComponentTest`, `TestCase`, channel assertions, and existing component mocks where applicable.
- Build configs through existing builders such as `MyConfig.create().setId("id0").build()`.
- Preserve intentional trailing `//` markers in fluent chains (see `.github/skills/oe-java-format/SKILL.md` for when to use them).
- Avoid custom helper methods unless they clearly improve readability; a shared static `prepareTest` helper for repeated `ComponentTest` setup is the endorsed exception (see "Shared Setup" below).
- Prefer a little duplication over abstractions that hide setup, inputs, execution, or expected behavior.
- Keep tests deterministic and close to the changed behavior.
- Avoid starting a full OSGi runtime unless the existing test style requires it.

### Shared Setup: `prepareTest` with Config Callback

When several tests in a class share the same `ComponentTest` setup (SUT, references, config activation), extract one `private static prepareTest` helper instead of repeating the boilerplate per test. Accept a `Consumer<MyConfig.Builder>` callback so each test customizes only its own config properties; this keeps the helper signature stable when tests need different config values. Existing idiom: `HeatingElementRegressionTest` in `io.openems.edge.controller.io.heatingelement`.

```java
private static ComponentTest prepareTest(Consumer<MyConfig.Builder> configCallback,
		OpenemsComponent... components) throws Exception {
	var test = new ComponentTest(new MyImpl()) //
			.addReference("componentManager", new DummyComponentManager(createDummyClock()));
	for (var component : components) {
		test.addComponent(component);
	}
	var config = MyConfig.create() //
			.setId("my0"); // shared defaults here
	configCallback.accept(config);
	return test.activate(config.build());
}
```

Because `prepareTest` returns the activated `ComponentTest`, each test is a single fluent builder chain - no intermediate variable. Start the config callback on a new line after the opening paren, indent its body one level deeper, and start further arguments on a new line at the argument level; give each setting of a multi-setting callback its own line:

```java
prepareTest(//
		c -> c //
				.setSomeProperty("value"), //
		new DummyComponent("component0")) //
		.next(new TestCase() //
				.input(...) //
				.output(...)) //
		.deactivate();
```

- Add references before `addComponent` calls; component lookup resolves against registered references.
- Put shared config defaults (e.g. `setId`) in the helper; the callback sets only what differs per test. Rely on `MyConfig.Builder` defaults where they exist.
- Keep inputs, execution, and expected outputs in the test itself - the helper hides setup only, not behavior.

## Controller Test Focus

For controller tests, consider only aspects relevant to the requested use case:

- scheduler and controller-order effects
- ESS, grid, PV, and load sign conventions
- relevant channel values and states
- meaningful min/max boundaries
- configuration activation or updates
- resulting channels, set-points, or power behavior

Do not automatically create tests for every item in this list.

## Validation

Use the Gradle wrapper and the narrowest relevant task.

On Windows PowerShell:

```powershell
.\gradlew.bat :bundle.name:test
.\gradlew.bat :bundle.name:checkstyleTest
```