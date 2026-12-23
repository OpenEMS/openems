package io.openems.edge.core.appmanager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.ComponentContext;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.session.Language;
import io.openems.common.utils.JsonUtils;
import io.openems.common.utils.StringUtils;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.user.User;
import io.openems.edge.core.appmanager.Type.GetParameterValues;
import io.openems.edge.core.appmanager.flag.Flag;
import io.openems.edge.core.appmanager.flag.Flags;

public abstract class AbstractOpenemsAppWithProps<//
		APP extends AbstractOpenemsAppWithProps<APP, PROPERTY, PARAMETER>, //
		PROPERTY extends Type<PROPERTY, APP, PARAMETER> & Nameable, //
		PARAMETER //
> extends AbstractOpenemsApp<PROPERTY> implements OpenemsApp {

	protected AbstractOpenemsAppWithProps(ComponentManager componentManager, ComponentContext componentContext,
			ConfigurationAdmin cm, ComponentUtil componentUtil) {
		super(componentManager, componentContext, cm, componentUtil);
	}

	protected String getId(ConfigurationTarget target, Map<PROPERTY, JsonElement> map, PROPERTY property)
			throws OpenemsException {
		final var parameter = this.singletonParameter(Language.DEFAULT);
		var componentId = Optional.ofNullable(property.def().getDefaultValue())
				.map(t -> t.get(this.getApp(), property, Language.DEFAULT, parameter.get()).getAsString())
				.orElseThrow(() -> new OpenemsException(
						"No default value set for Property '" + property + "' in app '" + this.getAppId() + "'"));
		return super.getId(target, map, property, componentId);
	}

	protected JsonElement getValueOrDefault(//
			final Map<PROPERTY, JsonElement> map, //
			final Language l, //
			final PROPERTY property, //
			final Function<PROPERTY, AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>> mapper, //
			final boolean canBeNull //
	) throws OpenemsNamedException {
		if (map.containsKey(property)) {
			return map.get(property);
		}
		final var parameter = this.singletonParameter(l);
		final var def = mapper.apply(property);
		if (def.getDefaultValue() == null) {
			if (canBeNull) {
				return null;
			}
			throw OpenemsError.JSON_HAS_NO_MEMBER.exception(property,
					StringUtils.toShortString(map.toString(), 100).replace("%", "%%"));
		}
		return def.getDefaultValue().get(this.getApp(), property, l, parameter.get());
	}

	protected <T> T getObjectOrNull(//
			final Map<PROPERTY, JsonElement> map, //
			final Language l, //
			final PROPERTY property, //
			final JsonSerializer<T> serializer //
	) throws OpenemsNamedException {
		final var value = this.getValueOrDefault(map, l, property, PROPERTY::def, true);
		if (value == null) {
			return null;
		}
		return serializer.deserialize(value);
	}

	protected <T> T getObject(//
			final Map<PROPERTY, JsonElement> map, //
			final Language l, //
			final PROPERTY property, //
			final JsonSerializer<T> serializer //
	) throws OpenemsNamedException {
		return serializer.deserialize(this.getValueOrDefault(map, l, property, PROPERTY::def, false));
	}

	protected String getString(//
			final Map<PROPERTY, JsonElement> map, //
			final Language l, //
			final PROPERTY property, //
			final Function<PROPERTY, AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>> mapper //
	) throws OpenemsNamedException {
		return JsonUtils.getAsString(this.getValueOrDefault(map, l, property, mapper, false));
	}

	protected String getString(//
			final Map<PROPERTY, JsonElement> map, //
			final Language l, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getString(map, l, property, PROPERTY::def);
	}

	protected String getString(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getString(map, Language.DEFAULT, property);
	}

	protected UUID getUuid(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return UUID.fromString(this.getString(map, Language.DEFAULT, property));
	}

	protected String getStringOrNull(//
			final Map<PROPERTY, JsonElement> map, //
			final Language l, //
			final PROPERTY property, //
			final Function<PROPERTY, AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>> mapper //
	) throws OpenemsNamedException {
		return JsonUtils.getAsOptionalString(this.getValueOrDefault(map, l, property, mapper, true)) //
				.orElse(null);
	}

	protected String getStringOrNull(//
			final Map<PROPERTY, JsonElement> map, //
			final Language l, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getStringOrNull(map, l, property, PROPERTY::def);
	}

	protected String getStringOrNull(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getStringOrNull(map, Language.DEFAULT, property, PROPERTY::def);
	}

	protected JsonArray getJsonArray(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return JsonUtils.getAsJsonArray(this.getValueOrDefault(map, Language.DEFAULT, property, PROPERTY::def, false));
	}

	protected JsonElement getJsonElementOrNull(final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getJsonElementOrNull(map, property, PROPERTY::def);
	}

	protected JsonElement getJsonElementOrNull(final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property, //
			final Function<PROPERTY, AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>> mapper //
	) throws OpenemsNamedException {
		var value = this.getValueOrDefault(map, Language.DEFAULT, property, mapper, true);
		return value == null //
				? JsonNull.INSTANCE //
				: value;
	}

	protected JsonObject getJsonObject(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return JsonUtils.getAsJsonObject(this.getValueOrDefault(map, Language.DEFAULT, property, PROPERTY::def, false));
	}

	protected int getInt(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property, //
			final Function<PROPERTY, AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>> mapper //
	) throws OpenemsNamedException {
		return JsonUtils.getAsInt(this.getValueOrDefault(map, Language.DEFAULT, property, mapper, false));
	}

	protected int getInt(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getInt(map, property, PROPERTY::def);
	}

	protected double getDouble(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property, //
			final Function<PROPERTY, AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>> mapper //
	) throws OpenemsNamedException {
		return JsonUtils.getAsDouble(this.getValueOrDefault(map, Language.DEFAULT, property, mapper, false));
	}

	protected double getDouble(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getDouble(map, property, PROPERTY::def);
	}

	protected <E extends Enum<E>> E getEnum(//
			final Map<PROPERTY, JsonElement> map, //
			final Class<E> enumType, //
			final PROPERTY property, //
			final Function<PROPERTY, AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>> mapper //
	) throws OpenemsNamedException {
		return JsonUtils.getAsEnum(enumType, this.getValueOrDefault(map, Language.DEFAULT, property, mapper, false));
	}

	protected <E extends Enum<E>> E getEnum(//
			final Map<PROPERTY, JsonElement> map, //
			final Class<E> enumType, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getEnum(map, enumType, property, PROPERTY::def);
	}

	@Override
	public final String mapPropName(String prop, String componentId, OpenemsAppInstance instance) {
		final var superMappedName = super.mapPropName(prop, componentId, instance);

		var result = Stream.of(this.propertyValues()).filter(p -> {
			final var bidirectionalName = p.def().getBidirectionalPropertyName();
			return bidirectionalName != null && bidirectionalName.equals(prop);
		}).findFirst().orElse(null);
		if (result != null) {
			return result.name();
		}
		if (Stream.of(this.propertyValues()).filter(p -> {
			return p.name().equals(superMappedName);
		}).noneMatch(p -> {
			return p.def().getBidirectionalPropertyName() != null;
		})) {
			return superMappedName;
		}
		return null;

	}

	protected boolean getBoolean(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property, //
			final Function<PROPERTY, AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>> mapper //
	) throws OpenemsNamedException {
		return JsonUtils.getAsBoolean(this.getValueOrDefault(map, Language.DEFAULT, property, mapper, false));
	}

	protected boolean getBoolean(//
			final Map<PROPERTY, JsonElement> map, //
			final PROPERTY property //
	) throws OpenemsNamedException {
		return this.getBoolean(map, property, PROPERTY::def);
	}

	@Override
	public OpenemsAppPropertyDefinition[] getProperties() {
		final var parameter = this.singletonParameter(Language.DEFAULT);
		return Arrays.stream(this.propertyValues()) //
				.map(t -> {
					return new OpenemsAppPropertyDefinition(//
							t.name(), //
							this.mapDefaultValue(t, parameter.get()), //
							t.def().isAllowedToSave(), //
							this.mapBidirectionalValue(t, parameter.get()), //
							this.mapValueMapper(t, parameter.get()) //
					);
				}) //
				.toArray(OpenemsAppPropertyDefinition[]::new);
	}

	@Override
	public AppAssistant getAppAssistant(User user) {
		final var language = user.getLanguage();
		final var parameter = this.singletonParameter(language, user);
		final var alias = this.getAlias(language, parameter.get());
		return AppAssistant.create(this.getName(language)) //
				.onlyIf(alias != null, t -> t.setAlias(alias)) //
				.fields(Arrays.stream(this.propertyValues()) //
						.filter(p -> p.def().getIsAllowedToSee() //
								.test(this.getApp(), p, language, parameter.get(), user)) //
						.filter(p -> p.def().getField() != null) //
						.map(p -> p.def().getField().get(this.getApp(), p, language, parameter.get()) //
								.readonly(!p.def().getIsAllowedToEdit() //
										.test(this.getApp(), p, language, parameter.get(), user)) //
								.build()) //
						.collect(JsonUtils.toJsonArray())) //
				.steps(this.configurationSteps(user)) //
				.build();
	}

	protected List<AppAssistant.AppConfigurationStep> configurationSteps(User user) {
		return Collections.emptyList();
	}

	private final String getAlias(Language language, PARAMETER parameter) {
		return Arrays.stream(this.propertyValues()) //
				.filter(p -> p.name().equals("ALIAS")) //
				.findFirst() //
				.flatMap(p -> {
					return Optional.ofNullable(p.def().getDefaultValue()) //
							.map(t -> t.get(this.getApp(), p, language, parameter)) // ;
							.flatMap(JsonUtils::getAsOptionalString);
				}).orElse(null);
	}

	@Override
	public AppConfiguration getAppConfiguration(//
			final ConfigurationTarget target, //
			final JsonObject config, //
			final Language language //
	) throws OpenemsNamedException {
		return super.getAppConfiguration(//
				target, //
				AbstractOpenemsApp.fillUpProperties(this, config), //
				language //
		);
	}

	private Function<Language, JsonElement> mapDefaultValue(//
			final PROPERTY property, //
			final PARAMETER parameter //
	) {
		return this.functionMapper(property, AppDef::getDefaultValue, defaultValue -> {
			return l -> {
				return defaultValue.get(this.getApp(), property, l, parameter);
			};
		});
	}

	private Function<JsonObject, JsonElement> mapBidirectionalValue(//
			final PROPERTY property, //
			final PARAMETER parameter //
	) {
		return this.functionMapper(property, AppDef::getBidirectionalValue, bidirectionalValue -> {
			return config -> {
				return bidirectionalValue.apply(this.getApp(), property, //
						Language.DEFAULT, parameter, config //
				);
			};
		});
	}

	private Function<JsonObject, JsonElement> mapValueMapper(//
			final PROPERTY property, //
			final PARAMETER parameter //
	) {
		return this.functionMapper(property, AppDef::getValueMapper, valueMapper -> {
			return config -> {
				return valueMapper.apply(this.getApp(), property, //
						Language.DEFAULT, parameter, config //
				);
			};
		});
	}

	private <M, R> R functionMapper(//
			final PROPERTY property, //
			final Function<AppDef<? super APP, ? super PROPERTY, ? super PARAMETER>, M> mapper, //
			final Function<M, R> resultMapper //
	) {
		final var firstResult = mapper.apply(property.def());
		if (firstResult == null) {
			return null;
		}

		return resultMapper.apply(firstResult);
	}

	private Singleton<PARAMETER> singletonParameter(Language l) {
		return this.singletonParameter(l, null);
	}

	private Singleton<PARAMETER> singletonParameter(Language l, User u) {
		var values = this.propertyValues();
		if (values.length == 0) {
			return null;
		}
		return new Singleton<>(() -> values[0].getParamter().apply(new GetParameterValues<>(this.getApp(), l, u)));
	}

	public static final class Singleton<T> {

		private final Supplier<T> objectSupplier;
		private T object = null;

		public Singleton(Supplier<T> objectSupplier) {
			this.objectSupplier = objectSupplier;
		}

		/**
		 * Gets the value. If the value hasn't been created yet it gets created.
		 * 
		 * @return the value
		 */
		public final T get() {
			if (this.object == null) {
				this.object = this.objectSupplier.get();
			}
			return this.object;
		}

	}

	@Override
	public final boolean assertCanEdit(String propName, User user) {
		final var prop = Stream.of(this.propertyValues())//
				.filter(property -> property.name().equals(propName))//
				.findFirst().orElseThrow(() -> new RuntimeException("Property " + propName + " does not exist"));
		return prop.def().getIsAllowedToEdit().test(this.getApp(), prop, user.getLanguage(),
				this.singletonParameter(user.getLanguage(), user).get(), user);
	}

	protected abstract APP getApp();

	@Override
	public Flag[] flags() {
		final var flags = new ArrayList<>();
		if (this.getStatus() == OpenemsAppStatus.BETA) {
			flags.add(Flags.SHOW_AFTER_KEY_REDEEM);
		}
		return flags.toArray(Flag[]::new);
	}

	protected OpenemsAppStatus getStatus() {
		return OpenemsAppStatus.STABLE;
	}

}
