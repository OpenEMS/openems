---
name: oe-logging
description: Use when writing or refactoring logging in OpenEMS Java Edge/Backend code — ContextLogger creation via getComponentLogger, log field placement, message format ({} placeholders vs concatenation), and argument wrapping.
---

# OpenEMS Logging Skill

Use this skill when adding or changing logging in Java Edge/Backend code, or when
migrating old-style `logInfo(log, message)` / `logWarn` / `logError` / `logDebug`
calls to the ContextLogger style. The old-style `logXxx(Logger, String)` methods on
`OpenemsComponent`, `AbstractOpenemsComponent`, `AbstractOpenemsBackendComponent`,
`AbstractContext` and `AbstractWebsocket` are deprecated — do not use them in new
code.

## Logger creation

- Edge components: `OpenemsComponent.getComponentLogger(...)`; backend components:
  `AbstractOpenemsBackendComponent.getComponentLogger(...)`.
- Prefer the one-arg form `getComponentLogger(this)` where safe: concrete class,
  category literal equals the class name, and no other class extends it.
- Keep the two-arg form `getComponentLogger(X.class, this)` for abstract classes,
  classes that are extended by others, and when pinning a stable category shared by
  all subclasses (one-arg would vary per runtime class).
- Helper/handler classes with a parent component use `getComponentLogger(X.class, parent)`.
  The constructor parameter stays even if no `parent` field is stored — do not add an
  unused `parent` field just for logging.
- State machine `AbstractContext` subclasses use `log(X.class)` from the context.
  In handlers that log on every path, predefine it at the top of
  `runAndGetNextState` like the other locals, then call `log.info(...)`:

```java
		final var log = context.log(getClass());
```

  Handlers keep the inline `context.log(getClass()).info(...)` at the log site
  only when a non-logging path repeats continuously over many cycles (e.g. a
  hysteresis wait that returns the current state), so the logger wrapper is not
  allocated on every one of those cycles.
- The logger category is the declaring class (or a deliberately implemented interface,
  e.g. `IoShelly1`). Never use another class's category — if a subclass hierarchy
  shares one logger, pin it to the common superclass (e.g. `AbstractRestApi.class`).

## Log field placement

- `private final Logger log` is the first **private-final** field of the class.
- Exactly one blank line above it.
- Visibility ordering is preserved: static fields first, then protected/public fields,
  then private fields with `log` first among them. Never move `log` above a
  protected/public field.

```java
public class MyImpl extends AbstractOpenemsComponent implements My, OpenemsComponent {

	private static final int MAX_RETRIES = 3;

	protected final ApiWorker apiWorker = new ApiWorker(this);

	private final Logger log = OpenemsComponent.getComponentLogger(this);
	private final StateMachine stateMachine = new StateMachine(State.UNDEFINED);
```

## Message format

No special handling for exceptions — exception details follow the same rules as
any other value.

- **One value at the end of the message: use plain concatenation, not `{}`.**

```java
	this.log.warn("Unhandled Notification: " + notification);
	this.log.warn("The temperatures could not be updated. " + e.getMessage());
```

- Value sits **mid-message**, or there are **multiple values**: use `{}` placeholders:

```java
	this.log.info("SunSpec initialization finished. {} Channels available.", this.channels().size());
	this.log.info("Set output [{}] to {} W.", address, power);
	this.log.error("{}: {}", e.getClass().getSimpleName(), e.getMessage());
	this.log.error("Unable to set output: [{}] {}", this.outputChannelAddress, e.getMessage());
```

- Never log the same exception twice. Join message and stack trace into one call —
  the throwable as last argument:

```java
	// wrong: two entries, message logged twice
	this.log.warn("Unable to close connection: " + e.getMessage());
	this.log.warn(e.getMessage(), e);

	// right: one entry with message and stack trace
	this.log.warn("Unable to close connection: " + e.getMessage(), e);
```

- Never call `e.printStackTrace()`. Pass the throwable to the logger instead:

```java
	// wrong: stack trace bypasses the logging framework
	this.log.error(e.getMessage());
	e.printStackTrace();

	// right: one entry with message and stack trace
	this.log.error(e.getMessage(), e);
```

- When migrating existing statements, preserve the message text byte-identical
  (including typos); do not silently reword log messages.

## Argument wrapping

- Multiple arguments always stay on the **same line**. If the whole statement fits
  within 120 columns (tabs count as 4), keep it on one line.
- If it does not fit, put the format literal on line 1 ending with `, //` and **all**
  arguments together on line 2, continuation indent +2 tabs. The `//` is a hard line
  break for the JDT formatter — without it the formatter greedily pulls arguments back
  onto line 1:

```java
			this.log.info("REST call by User [{}]: GET Channel [{}] Result [{}]", //
					user.getName(), channelAddress, result.toString());
```

- Arguments that are inherently multi-line expressions (stream chains, literal
  concatenations) are exempt; keep their existing structure and `//` markers.

## Formatting conformance

Every changed Java file must be equivalent to Eclipse "Source > Format" with the
project profile (`cnf/formatter.properties`). See `.github/skills/oe-java-format/SKILL.md`
for the headless formatter command (`eclipsec.exe ... JavaCodeFormatter`) and the
`dos2unix` line-ending restore. Note the headless formatter does not organize imports.
