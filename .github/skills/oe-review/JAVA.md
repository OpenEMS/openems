## Required References

Before applying this skill, read these files with the read_file tool:

- `AGENTS.md`
- `.github/skills/oe-review/CLEAN_CODE.md`

# Java Code Review Guide

Java review focus areas: Java 21/25 new features, concurrent programming (virtual threads), and code maintainability.

## Table of Contents

- Modern Java Features (21/25+)

- Stream API & Optional

- Concurrency & Virtual Threads

- Exception Handling

- Code Maintainability

- Review Checklist

---

## Modern Java Features (21/25+)

### Record Classes

```java

// ❌ Traditional POJO/DTO: too much boilerplate

public class UserDto {

    private final String name;

    private final int age;
 
    public UserDto(String name, int age) {

        this.name = name;

        this.age = age;

    }

    // getters, equals, hashCode, toString...

}
 
// ✅ Use Record: concise, immutable, semantically clear

public record UserDto(String name, int age) {

    // Compact constructor for validation

    public UserDto {

        if (age < 0) throw new IllegalArgumentException("Age cannot be negative");

    }

}

```

### Switch Expressions & Pattern Matching

```java

// ❌ Traditional switch: easy to forget break, verbose and error-prone

String type = "";

switch (obj) {

    case Integer i: // Java 16+

        type = String.format("int %d", i);

        break;

    case String s:

        type = String.format("string %s", s);

        break;

    default:

        type = "unknown";

}
 
// ✅ Switch expression: no fall-through risk, enforces return value

String type = switch (obj) {

    case Integer i -> "int %d".formatted(i);

    case String s  -> "string %s".formatted(s);

    case null      -> "null value"; // Java 21 null handling

    default        -> "unknown";

};

```

### Text Blocks

```java

// ❌ Concatenating SQL/JSON strings

String json = "{\n" +

              "  \"name\": \"Alice\",\n" +

              "  \"age\": 20\n" +

              "}";
 
// ✅ Use text blocks: what you see is what you get

String json = """

    {

      "name": "Alice",

      "age": 20

    }

    """;

```
 
---

## Stream API & Optional

### Avoid Overusing Stream

```java

// ❌ Simple loops don't need Stream (performance overhead + reduced readability)

items.stream().forEach(item -> {

    process(item);

});
 
// ✅ Use for-each directly in simple scenarios

for (var item : items) {

    process(item);

}
 
// ❌ Overly complex Stream chains

List<Dto> result = list.stream()

    .filter(...)

    .map(...)

    .peek(...)

    .sorted(...)

    .collect(...); // hard to debug
 
// ✅ Split into meaningful steps

var filtered = list.stream().filter(...).toList();

// ...

```

### Correct Optional Usage

```java

// ❌ Using Optional as a parameter or field (serialization issues, increased call complexity)

public void process(Optional<String> name) { ... }

public class User {

    private Optional<String> email; // not recommended

}
 
// ✅ Optional only as a return type

public Optional<User> findUser(String id) { ... }
 
// ❌ Using isPresent() + get() defeats the purpose of Optional

Optional<User> userOpt = findUser(id);

if (userOpt.isPresent()) {

    return userOpt.get().getName();

} else {

    return "Unknown";

}
 
// ✅ Use the functional API

return findUser(id)

    .map(User::getName)

    .orElse("Unknown");

```
 
---

## Concurrency & Virtual Threads

### Virtual Threads (Java 21+)

```java

// ❌ Traditional thread pool for large numbers of I/O-blocking tasks (resource exhaustion)

ExecutorService executor = Executors.newFixedThreadPool(100);
 
// ✅ Use virtual threads for I/O-intensive tasks (high throughput)

ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
 
// With virtual threads, blocking operations (DB queries, HTTP requests) barely consume OS thread resources

```

### Thread Safety

```java

// ❌ SimpleDateFormat is not thread-safe

private static final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
 
// ✅ Use DateTimeFormatter (Java 8+)

private static final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd");
 
// ❌ HashMap in a multi-threaded environment causes data loss

// ✅ Use ConcurrentHashMap

Map<String, String> cache = new ConcurrentHashMap<>();

```
 
---

## Exception Handling

### Global Exception Handling

```java

// ❌ Scattering try-catch everywhere that swallows exceptions or just prints stack traces

try {
    userService.create(user);
} catch (Exception e) {
    e.printStackTrace(); // never use in production
    return null; // silences the exception, caller has no idea what happened
}

public class UserNotFoundException extends RuntimeException { ... }
 

public class GlobalExceptionHandler {

    @ExceptionHandler(UserNotFoundException.class)
    public ProblemDetail handleNotFound(UserNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

}

// ✅ Use the built-in OpenemsException or an appropriate OpenemsError for API errors.
// Propagate existing OpenEMS exceptions unchanged. When converting other exceptions,
// wrap them in OpenemsException or map them to an appropriate OpenemsError and throw
// its exception(...) result. Do not swallow exceptions and do only introduce custom 
// API exception types where needed.

```

---

## Code Maintainability

### Actively Setting Channel Values (Final Variables without Initializer)

When a Channel value is computed in an if-else chain, declare the result variable `final` **without** an initializer, assign it exactly once in every branch, and call `setValue` once after the chain. This guarantees the Channel is actively set on every cycle and every execution path. The compiler enforces definite assignment: a missed branch fails compilation instead of leaving the Channel untouched with a stale value.

```java
final boolean isValid;
final Integer result;
if (conditionA) {
	isValid = true;
	result = computeA();
} else if (conditionB) {
	isValid = true;
	result = computeB();
} else {
	isValid = false;
	result = null; // actively set 'undefined'
}
setValue(this, ChannelId.IS_VALID, isValid);
setValue(this, ChannelId.RESULT, result);
```

Every path assigns the variables, so the `setValue` calls after the chain always execute - even when the result is `null`, which actively sets the Channel to 'undefined' instead of leaving a stale value.

### Translatable Channel Texts

User-facing Channel texts (e.g. State-Channels shown in the UI) must not be hardcoded via `Doc.text(...)`. Use `Doc.translationKey(...)` with a camelCase key and provide the translations in `translation_<lang>.properties` files in the same package as the interface (e.g. `translation_en.properties`, `translation_de.properties`). The texts are resolved via `TextProvider` from the ResourceBundle `<package>.translation`.

```java
SOURCE_CHANNEL_NOT_FOUND(Doc.of(Level.WARNING)//
		.translationKey(ThermometerFromChannel.class, "sourceChannelNotFound")), //
```

`translation_en.properties` (same package as the interface):

```properties
# ThermometerFromChannel
sourceChannelNotFound = The configured source Component or Channel could not be found.
```

---

## Review Checklist

### Basics & Standards

- [ ] OSGi DS lifecycle and `@Reference` semantics respected (no redundant null-checks/fallbacks for mandatory references or `@Activate`-initialized fields, no field nulling in `@Deactivate`, no resulting dead defensive code)

- [ ] Static `empty()` / null-object instances preferred over `null` where they eliminate scattered null-checks

- [ ] Modern Java 21/25 features used where appropriate (switch expressions, records, text blocks)

- [ ] For simple immutable data on enums or small value types, prefer a `public final` field over a trivial getter — do not clutter the API with getter methods that only return the field

- [ ] Unnamed variables/lambda parameters (`_`) used for intentionally unused values (Java 22+), e.g. `future.whenComplete((value, _) -> ...)`

- [ ] Enum identity compared with `==` on the enum (e.g. `ne.getError() == OpenemsError.COMMON_AUTHENTICATION_FAILED`), not via `getCode()` integer comparison

- [ ] `Serializable` classes (especially exceptions) declare `serialVersionUID`

- [ ] Deprecated classes avoided (`Date`, `Calendar`, `SimpleDateFormat`)

- [ ] Collection operations prefer Stream API or `Collections` utility methods

- [ ] `Optional` used only as a return type, not as a field or parameter

- [ ] Every Channel is actively set on every cycle and execution path - no branch leaves it stale; recommended pattern: `final` variables without initializer, assigned once per branch, single `setValue` after the if-else chain

- [ ] User-facing Channel texts use `Doc.translationKey(...)` with `translation_<lang>.properties` files in the same package instead of hardcoded `Doc.text(...)`

### Concurrency & Performance

- [ ] `volatile` used only for fields concurrently mutated and read without a shared lock

- [ ] Expensive side effects (config updates, reschedules, I/O) batched outside loops

- [ ] I/O-intensive tasks consider virtual threads

- [ ] Thread-safe classes used correctly (`ConcurrentHashMap` vs `HashMap`)

- [ ] Lock granularity is appropriate; no I/O inside locked sections

### Maintainability

- [ ] Critical business logic has sufficient unit test coverage

- [ ] Logging is appropriate (Slf4j used; no `System.out`; trace/debug messages built lazily via parameterized placeholders or `Supplier<String>` instead of eager string formatting/concatenation)

- [ ] Magic values extracted into constants or enums
