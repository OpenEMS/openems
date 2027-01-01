---
name: oe-app
description: Use when writing an OpenEMS App in the OpenEMS OSGi/bnd workspace, including app structure, properties, configuration, and translation tests.
---

# OpenEMS App Skill

Use this skill when creating or modifying an OpenEMS App (`io.openems.edge.app.*`).

## App Overview

An OpenEMS App is a reusable, installable component that bundles device drivers, controllers, and configurations. Apps follow a strict pattern and are tested for translation completeness.

### File Location

- Apps reside in `io.openems.edge.core/src/io/openems/edge/app/[category]/`
- Per-app tests go in the app's own test package, `io.openems.edge.core/test/io/openems/edge/app/[category]/`; the centralized translation test for all apps lives in `io.openems.edge.core/test/io/openems/edge/core/appmanager/`
- Shared properties go in `io.openems.edge.core/src/io/openems/edge/app/common/props/` or category-specific props files

## App Class Structure

### 1. Class Declaration

```java
@Component(name = "App.[Category].[Name]")
public class YourAppName 
        extends AbstractOpenemsAppWithProps<YourAppName, Property, Parameter.BundleParameter>
        implements OpenemsApp {
    // ...
}
```

- **Naming**: Follow the pattern `App.[Category].[Name]`, e.g., `App.Meter.CarloGavazzi`, `App.Ess.FixActivePower`
- **Extends**: Always extend `AbstractOpenemsAppWithProps<>` with generic types: `<AppClass, PropertyEnum, BundleParameter>`
- **Implements**: Always implement `OpenemsApp` and optionally `AppManagerUtilSupplier` if used

### 2. Property Enum

Define an inner enum implementing `Type<Property, AppName, Parameter.BundleParameter>`:

```java
public enum Property implements Type<Property, YourAppName, Parameter.BundleParameter> {
    // Component IDs (generated, required first)
    COMPONENT_ID(AppDef.componentId("componentId0")), //
    
    // Properties (at least one required)
    ALIAS(alias()), //
    OTHER_PROPERTY(AppDef.copyOfGeneric(...)), //
    ;
    
    private final AppDef<? super YourAppName, ? super Property, ? super BundleParameter> def;
    
    Property(AppDef<? super YourAppName, ? super Property, ? super BundleParameter> def) {
        this.def = def;
    }
    
    @Override
    public Type<Property, YourAppName, BundleParameter> self() {
        return this;
    }
    
    @Override
    public AppDef<? super YourAppName, ? super Property, ? super BundleParameter> def() {
        return this.def;
    }
    
    @Override
    public Function<GetParameterValues<YourAppName>, BundleParameter> getParamter() {
        return Parameter.functionOf(AbstractOpenemsApp::getTranslationBundle);
    }
}
```

**Key Points:**
- Component IDs come first (e.g., `COMPONENT_ID(AppDef.componentId("componentId0"))`)
- Use static imports from `CommonProps`, `ComponentProps`, `MeterProps`, `CommunicationProps`, etc.
- Each property must have a default value or explicit handling in tests
- Use [`AppDef.copyOfGeneric(...)`](../../../io.openems.edge.core/src/io/openems/edge/core/appmanager/AppDef.java) to clone and customize shared property definitions

### 3. Constructor

```java
@Activate
public YourAppName(
        @Reference ComponentManager componentManager,
        ComponentContext componentContext,
        @Reference ConfigurationAdmin cm,
        @Reference ComponentUtil componentUtil
        // Additional @Reference fields as needed
) {
    super(componentManager, componentContext, cm, componentUtil);
    // Store additional references if needed
}
```

**Annotations:**
- `@Activate`: Marks the constructor as the OSGi activation point
- `@Reference`: Injected by OSGi; do NOT annotate `ComponentContext`
- Common dependencies: `ComponentManager`, `ConfigurationAdmin`, `ComponentUtil`, `AppManagerUtil`

### 4. Required Methods

Implement these `OpenemsApp` methods:

#### `appPropertyConfigurationFactory()`

```java
@Override
protected ThrowingTriFunction<ConfigurationTarget, Map<Property, JsonElement>, Language, AppConfiguration, OpenemsNamedException> 
appPropertyConfigurationFactory() {
    return (target, properties, language) -> {
        // Extract values
        final var componentId = this.getId(target, properties, Property.COMPONENT_ID);
        final var alias = this.getString(properties, language, Property.ALIAS);
        final var otherValue = this.getString(properties, Property.OTHER_PROPERTY);
        
        // Build components
        var components = Lists.newArrayList(
            new EdgeConfig.Component(
                componentId, 
                alias, 
                "Namespace.Component.Type",
                JsonUtils.buildJsonObject()
                    .addProperty("key1", value1)
                    .addProperty("key2", value2)
                    .build()
            )
        );
        
        // Return configuration with tasks
        return AppConfiguration.create()
            .addTask(Tasks.component(components))
            // Add scheduler/dependency tasks as needed
            .build();
    };
}
```

**Helper Methods:**
- `this.getId(target, properties, PROPERTY)`: Get/generate component ID
- `this.getString(properties, language, PROPERTY)`: Get translated string
- `this.getString(properties, PROPERTY)`: Get string without translation
- `this.getInt(properties, PROPERTY)`: Get integer
- `this.getBoolean(properties, PROPERTY)`: Get boolean
- Usage of `Tasks`: `component()`, `schedulerByCentralOrder()`, etc.

#### `getCardinality()`

```java
@Override
public OpenemsAppCardinality getCardinality() {
    return OpenemsAppCardinality.MULTIPLE;  // or SINGLE
}
```

- `MULTIPLE`: Multiple instances of this app can be installed
- `SINGLE`: Only one instance per system

#### `getCategories()`

```java
@Override
public OpenemsAppCategory[] getCategories() {
    return new OpenemsAppCategory[] { OpenemsAppCategory.METER };
}
```

- Return appropriate category/ies from `OpenemsAppCategory` enum

#### `getApp()`

```java
@Override
protected YourAppName getApp() {
    return this;
}
```

Required for the generic base class.

#### `propertyValues()`

```java
@Override
protected Property[] propertyValues() {
    return Property.values();
}
```

Required for the generic base class.

### 5. Optional Methods

If the app uses `AppManagerUtil`:

```java
@Override
public AppManagerUtil getAppManagerUtil() {
    return this.appManagerUtil;
}
```

## Shared Properties

### Location & Pattern

- **CommonProps**: Alias, phase rotation, general properties
- **CommunicationProps**: IP, port, Modbus unit ID, Modbus ID
- **ComponentProps**: Device ID pickers
- **MeterProps**: Meter-specific properties (type, invert, etc.)
- **[Category]Props**: Category-specific props (e.g., `EvcsProps`)

### Extracting Shared Properties

If you find yourself duplicating property definitions across apps:

1. Create or update `[Category]Props.java`
2. Add a static factory method:
   ```java
   public static final AppDef<OpenemsApp, Nameable, BundleProvider> myProperty() {
       return AppDef.copyOfGeneric(CommonProps.defaultDef(), def -> def
           .setTranslatedLabel("key.label")
           .setDefaultValue(defaultValue)
           .setField(JsonFormlyUtil::buildCheckboxFromNameable)
       );
   }
   ```
3. Use it in your app: `MY_PROPERTY(YourCategoryProps.myProperty())`
4. Update all affected apps to use the new shared property

### Default Values for New Properties

Every new property added to an existing app **must have a default value**:

```java
EXISTING_PROPERTY(AppDef.copyOfGeneric(SomeProps.prop(), def -> def
    .setDefaultValue(3)  // Required for backward compatibility
))
```

## Translation Tests

### Adding Translation Keys

All user-facing text must be translated. Add keys to:
- `io.openems.edge.core/src/io/openems/edge/core/appmanager/translation_en.properties`
- `io.openems.edge.core/src/io/openems/edge/core/appmanager/translation_de.properties`

Keys follow the pattern: `App.[Category].[Name].[field]`

Example:
```properties
# translation_en.properties
App.Meter.CarloGavazzi.label=Carlo Gavazzi Meter
App.Meter.CarloGavazzi.mountType.label=Meter Type
App.Meter.CarloGavazzi.modbusUnitId.description=Modbus Unit ID (default: 6)
```

### Translation Test

Create a per-app test in the app's own test package `io.openems.edge.core/test/io/openems/edge/app/[category]/` (the centralized translation test for all apps is `TestTranslations.java` in `io.openems.edge.core/test/io/openems/edge/core/appmanager/`):

```java
package io.openems.edge.app.[category];

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.openems.common.session.Language;

public class YourAppNameTranslationTest {

    @Test
    public void testEnglishTranslations() {
        this.testTranslations(Language.EN);
    }

    @Test
    public void testGermanTranslations() {
        this.testTranslations(Language.DE);
    }

    private void testTranslations(Language language) {
        final var debugTranslator = TranslationUtil.enableDebugMode();

        // Create an instance and trigger translation lookups
        // For simple apps:
        for (var property : YourAppName.Property.values()) {
            property.def().getReadableName(language);
            property.def().getDescription(language);
        }

        assertTrue(
            "Missing Translation Keys for Language " + language + " ["
                + String.join(", ", debugTranslator.getMissingKeys()) + "]",
            debugTranslator.getMissingKeys().isEmpty()
        );
    }
}
```

**Pattern:**
- Enable debug mode: `TranslationUtil.enableDebugMode()`
- Trigger all translation lookups in your app
- Check that `getMissingKeys()` is empty for both languages

Run tests:
```powershell
.\gradlew.bat :io.openems.edge.core:test --tests "*TranslationTest"
```

## Best Practices

1. **Prefer Existing Utilities**: Use `CommonProps`, `ComponentProps`, `CommunicationProps`, and category-specific props files.
2. **Preserve Behavior**: When modifying an app, ensure backward compatibility unless explicitly breaking it.
3. **Default Values**: All new properties in existing apps must have defaults.
4. **Small, Focused Diffs**: Avoid unrelated reformatting or refactoring in the same change.
5. **Component IDs First**: In the Property enum, define component IDs before properties.
6. **Translations First**: Add translation keys before running tests to avoid debug noise.
7. **Test All Languages**: Always test both EN and DE translations.

## Validation

Run validation for your app bundle:

```powershell
# Test translation completeness
.\gradlew.bat :io.openems.edge.core:test --tests "*TranslationTest"

# Check style
.\gradlew.bat :io.openems.edge.core:checkstyleMain

# Full app bundle tests
.\gradlew.bat :io.openems.edge.core:test
```

## Common Patterns

### Multiple Component Configuration

```java
var components = Lists.newArrayList(
    new EdgeConfig.Component(...),
    new EdgeConfig.Component(...),
    new EdgeConfig.Component(...)
);

return AppConfiguration.create()
    .addTask(Tasks.component(components))
    .build();
```

### Conditional Properties

```java
.onlyIf(target == ConfigurationTarget.ADD, 
    b -> b.addProperty("newOption", "defaultValue"))
```

### Scheduler Integration

```java
return AppConfiguration.create()
    .addTask(Tasks.component(components))
    .addTask(Tasks.schedulerByCentralOrder(
        new SchedulerComponent(ctrlId, "Namespace.Controller.Type", this.getAppId())
    ))
    .build();
```

### Bridge/Modbus Configuration

```java
new EdgeConfig.Component(
    modbusId, 
    "Modbus TCP",
    "Bridge.Modbus.Tcp",
    JsonUtils.buildJsonObject()
        .addProperty("ip", ipAddress)
        .addProperty("port", port)
        .build()
)
```

For Modbus group configuration, use `CommunicationProps.modbusGroup()`.

## References

- **Base Class**: `AbstractOpenemsAppWithProps`
- **AppDef**: For property definition patterns
- **Tasks**: `io.openems.edge.core.appmanager.dependency.Tasks`
- **Example Apps**: `io.openems.edge.app.meter.*`, `io.openems.edge.app.ess.*`
- **Properties**: `io.openems.edge.app.common.props.*`

