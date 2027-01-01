package io.openems.edge.app.common.props;

import static io.openems.common.utils.JsonUtils.toJsonArray;
import static io.openems.edge.app.common.props.CommonProps.defaultDef;
import static io.openems.edge.app.integratedsystem.FeneconHomeComponents.isHardwareInstalledForMasterBox;
import static io.openems.edge.core.appmanager.TranslationUtil.getTranslation;
import static io.openems.edge.core.appmanager.TranslationUtil.translate;
import static io.openems.edge.core.appmanager.formly.builder.selectgroup.Option.buildOption;
import static io.openems.edge.core.appmanager.formly.builder.selectgroup.OptionGroup.buildOptionGroup;
import static java.util.Collections.emptyList;
import static java.util.stream.Collectors.joining;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;

import io.openems.common.session.Language;
import io.openems.common.session.Role;
import io.openems.common.utils.JsonUtils;
import io.openems.common.utils.StringUtils;
import io.openems.edge.app.hardware.IoGpio;
import io.openems.edge.app.meter.shelly.diy.AppShellyMeterDiy;
import io.openems.edge.common.channel.BooleanWriteChannel;
import io.openems.edge.common.user.User;
import io.openems.edge.core.appmanager.AbstractOpenemsApp;
import io.openems.edge.core.appmanager.AppDef;
import io.openems.edge.core.appmanager.ComponentUtil;
import io.openems.edge.core.appmanager.ComponentUtil.PreferredRelay;
import io.openems.edge.core.appmanager.ComponentUtil.RelayContactInfo;
import io.openems.edge.core.appmanager.ComponentUtil.RelayInfo;
import io.openems.edge.core.appmanager.ComponentUtilSupplier;
import io.openems.edge.core.appmanager.Nameable;
import io.openems.edge.core.appmanager.OpenemsApp;
import io.openems.edge.core.appmanager.OpenemsAppInstance;
import io.openems.edge.core.appmanager.Type;
import io.openems.edge.core.appmanager.Type.Parameter.BundleProvider;
import io.openems.edge.core.appmanager.formly.Exp;
import io.openems.edge.core.appmanager.formly.JsonFormlyUtil;
import io.openems.edge.core.appmanager.formly.expression.BooleanExpression;
import io.openems.edge.core.appmanager.formly.expression.StringExpression;
import io.openems.edge.core.appmanager.formly.expression.Variable;
import io.openems.edge.core.appmanager.validator.relaycount.CheckRelayCountFilters;
import io.openems.edge.io.api.DigitalOutput;

public final class RelayProps {

	public static record RelayContactInformation(//
			String[] preferredRelays, //
			List<RelayInfo> allRelays, //
			List<PreferredRelay> defaultRelays //
	) {
	}

	public record RelayContactFilter(//
			Predicate<DigitalOutput> componentFilter, //
			Function<DigitalOutput, String> componentAliasMapper, //
			BiPredicate<DigitalOutput, BooleanWriteChannel> channelFilter, //
			BiFunction<DigitalOutput, BooleanWriteChannel, String> channelAliasMapper, //
			BiFunction<DigitalOutput, BooleanWriteChannel, List<String>> disabledReasons //
	) {

		/**
		 * Creates a new {@link RelayContactFilter}.
		 * 
		 * @return the {@link RelayContactFilter}
		 */
		public static RelayContactFilter create() {
			return new RelayContactFilter(null, null, null, null, null);
		}

		public RelayContactFilter {
			if (componentFilter == null) {
				componentFilter = _ -> true;
			}
			if (channelFilter == null) {
				channelFilter = (_, _) -> true;
			}
			if (disabledReasons == null) {
				disabledReasons = (_, _) -> emptyList();
			}
		}

		/**
		 * Creates a copy of the current {@link RelayContactFilter} with the
		 * componentFilter replaced with the new one.
		 * 
		 * @param componentFilter the new componentFilter
		 * @return a new {@link RelayContactFilter}
		 */
		public RelayContactFilter withComponentFilter(Predicate<DigitalOutput> componentFilter) {
			return new RelayContactFilter(componentFilter == null ? _ -> true : componentFilter,
					this.componentAliasMapper, this.channelFilter, this.channelAliasMapper, this.disabledReasons);
		}

		/**
		 * Creates a copy of the current {@link RelayContactFilter} with the
		 * componentAliasMapper replaced with the new one.
		 * 
		 * @param componentAliasMapper the new componentAliasMapper
		 * @return a new {@link RelayContactFilter}
		 */
		public RelayContactFilter withComponentAliasMapper(Function<DigitalOutput, String> componentAliasMapper) {
			return new RelayContactFilter(this.componentFilter, componentAliasMapper, this.channelFilter,
					this.channelAliasMapper, this.disabledReasons);
		}

		/**
		 * Creates a copy of the current {@link RelayContactFilter} with the
		 * channelFilter replaced with the new one.
		 * 
		 * @param channelFilter the new channelFilter
		 * @return a new {@link RelayContactFilter}
		 */
		public RelayContactFilter withChannelFilter(BiPredicate<DigitalOutput, BooleanWriteChannel> channelFilter) {
			return new RelayContactFilter(this.componentFilter, this.componentAliasMapper,
					channelFilter == null ? (_, _) -> true : channelFilter, this.channelAliasMapper,
					this.disabledReasons);
		}

		/**
		 * Creates a copy of the current {@link RelayContactFilter} with the
		 * channelAliasMapper replaced with the new one.
		 * 
		 * @param channelAliasMapper the new channelAliasMapper
		 * @return a new {@link RelayContactFilter}
		 */
		public RelayContactFilter withChannelAliasMapper(
				BiFunction<DigitalOutput, BooleanWriteChannel, String> channelAliasMapper) {
			return new RelayContactFilter(this.componentFilter, this.componentAliasMapper, this.channelFilter,
					channelAliasMapper, this.disabledReasons);
		}

		/**
		 * Creates a copy of the current {@link RelayContactFilter} with the
		 * disabledReasons replaced with the new one.
		 * 
		 * @param disabledReasons the new disabledReasons
		 * @return a new {@link RelayContactFilter}
		 */
		public RelayContactFilter withDisabledReasons(
				BiFunction<DigitalOutput, BooleanWriteChannel, List<String>> disabledReasons) {
			return new RelayContactFilter(this.componentFilter, this.componentAliasMapper, this.channelFilter,
					this.channelAliasMapper, disabledReasons == null ? (_, _) -> emptyList() : disabledReasons);
		}

	}

	/**
	 * Provider interface for a {@link RelayContactInformation}.
	 */
	public interface RelayContactInformationProvider {

		/**
		 * Provides a {@link RelayContactInformation}.
		 * 
		 * @return the {@link RelayContactInformation}
		 */
		RelayContactInformation relayContactInformation();

	}

	/**
	 * Utility method to create a {@link RelayContactInformation}.
	 * 
	 * @param util            the {@link ComponentUtil}
	 * @param numberOfRelays  the number of relays
	 * @param filter          the {@link RelayContactFilter}
	 * @param preferredRelays the {@link PreferredRelay PreferredRelays}
	 * @return the created {@link RelayContactInformation}
	 * @see RelayContactInformationProvider
	 */
	public static RelayContactInformation createPhaseInformation(//
			final ComponentUtil util, //
			final int numberOfRelays, //
			final List<RelayContactFilter> filter, //
			final List<PreferredRelay> preferredRelays //
	) {
		final var relayInfos = util.getAllRelayInfos(ComponentUtil.CORE_COMPONENT_IDS, //
				component -> filter.stream() //
						.map(RelayContactFilter::componentFilter) //
						.filter(Objects::nonNull) //
						.allMatch(t -> t.test(component)), //
				component -> filter.stream() //
						.map(RelayContactFilter::componentAliasMapper) //
						.filter(Objects::nonNull) //
						.map(t -> t.apply(component)) //
						.findAny().orElse(component.alias()), //
				(component, channel) -> filter.stream() //
						.map(RelayContactFilter::channelFilter) //
						.filter(Objects::nonNull) //
						.allMatch(t -> t.test(component, channel)), //
				(component, channel) -> filter.stream() //
						.map(RelayContactFilter::channelAliasMapper) //
						.filter(Objects::nonNull) //
						.map(t -> t.apply(component, channel)) //
						.findAny().orElse(channel.address().toString()), //
				(component, channel) -> filter.stream() //
						.map(RelayContactFilter::disabledReasons) //
						.filter(Objects::nonNull) //
						.map(t -> t.apply(component, channel)) //
						.flatMap(Collection::stream) //
						.toList());

		return new RelayContactInformation(//
				util.getPreferredRelays(relayInfos, numberOfRelays, preferredRelays), //
				relayInfos, //
				preferredRelays //
		);
	}

	/**
	 * Creates an empty {@link RelayContactFilter}.
	 * 
	 * @return the {@link RelayContactFilter}
	 */
	public static RelayContactFilter emptyFilter() {
		return RelayContactFilter.create();
	}

	/**
	 * Creates a {@link RelayContactFilter} for a home.
	 * 
	 * @param l                     the current language
	 * @param isHomeInstalled       if a home is installed; can be obtained with
	 *                              {@link PropsUtil#isHomeInstalled(io.openems.edge.core.appmanager.AppManagerUtil)}
	 * @param onlyHighVoltageRelays determines which relay channels are disabled
	 * @param deviceHardware        the {@link OpenemsAppInstance} of the device
	 *                              hardware
	 * @return the {@link RelayContactFilter}
	 */
	public static RelayContactFilter feneconHomeFilter(//
			final Language l, //
			final boolean isHomeInstalled, //
			final boolean onlyHighVoltageRelays, //
			final OpenemsAppInstance deviceHardware //
	) {
		if (!isHomeInstalled || isHardwareInstalledForMasterBox(deviceHardware)) {
			return emptyFilter();
		}
		final var bundle = AbstractOpenemsApp.getTranslationBundle(l);
		final List<String> highVoltageRelays = List.of("Relay5", "Relay6");
		String startupBatteryRelay = "Relay4";
		final List<String> channelFilter = List.of(startupBatteryRelay, "Relay7", "Relay8");

		return createRelayContactFilter(bundle, onlyHighVoltageRelays, highVoltageRelays, channelFilter);
	}

	/**
	 * Creates a {@link RelayContactFilter} for a techbase CM4 Gen 3.
	 * 
	 * @param l                     the current language
	 * @param onlyHighVoltageRelays determines which relay channels are disabled
	 * @param deviceHardware        the {@link OpenemsAppInstance} of the device
	 * @return the {@link RelayContactFilter}
	 */
	public static RelayContactFilter techbaseCm4Gen3Filter(//
			final Language l, //
			final boolean onlyHighVoltageRelays, //
			final OpenemsAppInstance deviceHardware //
	) {
		if (!isHardwareInstalledForMasterBox(deviceHardware)) {
			return emptyFilter();
		}
		final var bundle = AbstractOpenemsApp.getTranslationBundle(l);
		final List<String> highVoltageRelays = List.of("Relay4", "Relay5");
		final String startUpBatteryRelay = "Relay6";

		return createRelayContactFilter(bundle, onlyHighVoltageRelays, highVoltageRelays, List.of(startUpBatteryRelay));
	}

	/**
	 * Creates a {@link RelayContactFilter} for {@link IoGpio} components.
	 * 
	 * @return the {@link RelayContactFilter}
	 */
	public static RelayContactFilter gpioFilter() {
		return RelayContactFilter.create() //
				.withComponentFilter(t -> !t.serviceFactoryPid().equals("IO.Gpio"));
	}

	/**
	 * Creates a {@link RelayContactFilter} for {@link AppShellyMeterDiy}
	 * components.
	 *
	 * @return the {@link RelayContactFilter}
	 */
	public static RelayContactFilter shellyFilter() {
		return RelayContactFilter.create() //
				.withComponentFilter(t -> !isShelly(t));
	}

	/**
	 * Checks if the given {@link User} may use Shelly relays, i.e. the user is not
	 * null and has at least the {@link Role#ADMIN} role.
	 *
	 * @param user the current {@link User}; can be null
	 * @return true if the user may use Shelly relays
	 */
	public static boolean canUseShellyRelay(User user) {
		return user != null && user.getRole().isAtLeast(Role.ADMIN);
	}

	/**
	 * Adds the given shelly filter to the given filters if the given {@link User}
	 * may not use Shelly relays, see {@link #canUseShellyRelay(User)}.
	 *
	 * @param <T>          the filter type
	 * @param filters      the filters to add to
	 * @param user         the current {@link User}; can be null
	 * @param shellyFilter the shelly filter to add, e.g. {@link #shellyFilter()} or
	 *                     {@link CheckRelayCountFilters#shelly()}
	 */
	public static <T> void addShellyFilter(List<T> filters, User user, Supplier<T> shellyFilter) {
		if (!canUseShellyRelay(user)) {
			filters.add(shellyFilter.get());
		}
	}

	/**
	 * Creates the {@link PreferredRelay} if a Home 20/30 relay board is installed.
	 * 
	 * @param isHomeInstalled if a Home is installed
	 * @param preferredRelays the relay contacts
	 * @return the {@link PreferredRelay} configuration
	 */
	public static PreferredRelay feneconHome2030PreferredRelays(boolean isHomeInstalled, int[] preferredRelays) {
		return new PreferredRelay(relayInfo -> {
			if (!isHomeInstalled) {
				return false;
			}
			if (relayInfo.numberOfChannels() != 8) {
				return false;
			}
			return "io0".equals(relayInfo.id());
		}, preferredRelays);
	}

	// TODO remove when channels have their own alias
	private static String relayAliasMapper(//
			ResourceBundle bundle, //
			BooleanWriteChannel booleanWriteChannel //
	) {
		for (final var iface : booleanWriteChannel.getComponent().getClass().getInterfaces()) {
			var alias = switch (iface.getCanonicalName()) {
			case "io.openems.edge.io.kmtronic.four.IoKmtronicRelay4Port" ->
				switch (booleanWriteChannel.address().getChannelId()) {
				case "Relay1" -> translate(bundle, "relay.kmTronicRelay4Port.description", 1, 11, 12);
				case "Relay2" -> translate(bundle, "relay.kmTronicRelay4Port.description", 2, 13, 14);
				case "Relay3" -> translate(bundle, "relay.kmTronicRelay4Port.description", 1, 15, 16);
				default -> null;
				};
			case "io.openems.edge.io.kmtronic.eight.IoKmtronicRelay8Port" -> {
				if (!"io0".equals(booleanWriteChannel.getComponent().id())) {
					yield null;
				}
				yield switch (booleanWriteChannel.address().getChannelId()) {
				case "Relay1" -> translate(bundle, "relay.harting10pole.description", 1, 3, 4, 230, 10);
				case "Relay2" -> translate(bundle, "relay.harting10pole.description", 2, 5, 6, 230, 10);
				case "Relay3" -> translate(bundle, "relay.harting10pole.description", 3, 7, 8, 230, 10);
				case "Relay5" -> translate(bundle, "relay.harting16pole.description", 5, 5, 6, 24, 1);
				case "Relay6" -> translate(bundle, "relay.harting16pole.description", 6, 7, 8, 24, 1);
				default -> null;
				};
			}
			case "io.openems.edge.system.fenecon.masterbox2v0.relay.IoMasterBox2v0Relay" ->
				switch (booleanWriteChannel.address().getChannelId()) {
				case "Relay1" -> translate(bundle, "relay.harting10pole.description", 1, 3, 4, 230, 10);
				case "Relay2" -> translate(bundle, "relay.harting10pole.description", 2, 5, 6, 230, 10);
				case "Relay3" -> translate(bundle, "relay.harting10pole.description", 3, 7, 8, 230, 10);
				case "Relay4" -> translate(bundle, "relay.harting16pole.description", 4, 5, 6, 24, 2);
				case "Relay5" -> translate(bundle, "relay.harting16pole.description", 5, 7, 8, 24, 2);
				default -> null;
				};
			default -> null;
			};
			if (alias != null) {
				return alias;
			}
		}
		return booleanWriteChannel.address().toString();
	}

	private static RelayContactFilter createRelayContactFilter(//
			ResourceBundle bundle, //
			boolean onlyHighVoltageRelays, //
			List<String> highVoltageRelays, //
			List<String> channelFilter //
	) {
		return RelayContactFilter.create() //
				.withChannelFilter((component, channel) -> //
				!("io0".equals(component.id())
						&& channelFilter.stream().anyMatch(c -> c.equals(channel.channelId().id())))) //
				.withChannelAliasMapper((_, channel) -> relayAliasMapper(bundle, channel)) //
				.withDisabledReasons((component, channel) -> {
					if (!onlyHighVoltageRelays) {
						return emptyList();
					}
					if ("io0".equals(component.id()) //
							&& highVoltageRelays.stream() //
									.anyMatch(c -> c.equals(channel.channelId().id()))) {
						return List.of(translate(bundle, "relay.notApproved"));
					}
					return emptyList();
				});
	}

	/**
	 * Creates a {@link AppDef} for selecting a relay contact. Sets the default
	 * value from the {@link RelayContactInformation} and also disables options
	 * which are already used by other components.
	 * 
	 * @param <P>             the type of the parameter
	 * @param contactPosition the number of the contacts to select e. g. a HeatPump
	 *                        app needs 2 relay contacts to be configured pass 1 for
	 *                        the first and 2 for the second one.
	 * @param allContacts     the other names of contacts
	 * @return the {@link AppDef}
	 */
	public static <P extends BundleProvider & RelayContactInformationProvider> //
			AppDef<OpenemsApp, Nameable, P> relayContactDef(int contactPosition, Nameable... allContacts) {
		return relayContactDef(false, contactPosition, allContacts);
	}

	/**
	 * Creates a {@link AppDef} for selecting a relay contact. Sets the default
	 * value from the {@link RelayContactInformation} and also disables options
	 * which are already used by other components.
	 * 
	 * @param <P>             the type of the parameter
	 * @param isMulti         if the selection is an array of channel
	 * @param contactPosition the number of the contacts to select e. g. a HeatPump
	 *                        app needs 2 relay contacts to be configured pass 1 for
	 *                        the first and 2 for the second one.
	 * @param allContacts     the other names of contacts
	 * @return the {@link AppDef}
	 */
	public static <P extends BundleProvider & RelayContactInformationProvider> //
			AppDef<OpenemsApp, Nameable, P> relayContactDef(boolean isMulti, int contactPosition,
					Nameable... allContacts) {
		return AppDef.copyOfGeneric(defaultDef(), def -> {
			def.setDefaultValue((_, _, _, parameter) -> {
				final var preferredRelay = parameter.relayContactInformation().preferredRelays[contactPosition - 1];
				final var value = preferredRelay == null ? JsonNull.INSTANCE : new JsonPrimitive(preferredRelay);
				if (isMulti) {
					if (value.isJsonNull()) {
						return new JsonArray();
					}
					return JsonUtils.buildJsonArray() //
							.add(value) //
							.build();
				}
				return value;
			});
			def.setField(JsonFormlyUtil::buildSelectGroupFromNameable, (_, property, _, parameter, field) -> {
				field.setMulti(isMulti);
				field.setMissingOptionsText(translate(parameter.bundle(), "relay.missingOptions"));

				final var information = parameter.relayContactInformation();
				final var defaultString = " (" + getTranslation(parameter.bundle(), "relay.defaultRelayContact") + ")";

				final BiFunction<Nameable, RelayContactInfo, BooleanExpression> singleDisabledExpression = (nameable,
						channel) -> {
					return Exp.initialModelValue(nameable).isArray()
							.ifElse(Exp.initialModelValue(nameable).asArray()
									.every(t -> t.notEqual(Exp.staticValue(channel.channel()))),
									Exp.initialModelValue(nameable).notEqual(Exp.staticValue(channel.channel())));
				};

				final Function<RelayContactInfo, BooleanExpression> disabledExpressionFunction = channel -> {
					if (channel.usingComponents().isEmpty() //
							&& channel.disabledReasons().isEmpty()) {
						return null;
					}

					var exp = singleDisabledExpression.apply(property, channel);
					for (final var nameable : allContacts) {
						if (nameable.name().equals(property.name())) {
							continue;
						}
						exp = exp.and(singleDisabledExpression.apply(nameable, channel));
					}

					return exp;
				};

				final BiFunction<Nameable, RelayContactInfo, BooleanExpression> singleTitleExpression = (nameable,
						channel) -> {
					return Exp.initialModelValue(nameable).isArray()
							.ifElse(Exp.initialModelValue(nameable).asArray()
									.some(t -> t.equal(Exp.staticValue(channel.channel()))),
									Exp.initialModelValue(nameable).equal(Exp.staticValue(channel.channel())));
				};

				final BiFunction<RelayInfo, RelayContactInfo, StringExpression> titleExpressionFunction = (relayInfo,
						channelInfo) -> {
					final var isDefault = information.defaultRelays().stream() //
							.filter(t -> t.matchesRelay().test(relayInfo)) //
							.map(PreferredRelay::preferredRelays) //
							// Preferred relay definitions may cover only some requested contacts.
							.filter(t -> t.length >= contactPosition) //
							.findAny() //
							.map(t -> relayInfo.channels().stream()
									.filter(r -> r.position() == t[contactPosition - 1] - 1) //
									.findAny().map(channelInfo::equals).orElse(false))
							.orElse(false);

					final var channelDisplayName = channelInfo.getDisplayName() + (isDefault ? defaultString : "");
					if (channelInfo.usingComponents().isEmpty()) {
						return StringExpression.of(channelDisplayName + (channelInfo.disabledReasons().isEmpty() ? ""
								: (" - " + String.join(", ", channelInfo.disabledReasons()))));
					}

					final var componentsString = channelInfo.usingComponents().stream() //
							.map(c -> c.alias().isBlank() ? c.id() : c.alias()) //
							.map(t -> "\\'" + t + "\\'") //
							.collect(joining(", "));

					var exp = singleTitleExpression.apply(property, channelInfo);
					for (final var nameable : allContacts) {
						if (nameable.name().equals(property.name())) {
							continue;
						}
						exp = exp.or(singleTitleExpression.apply(nameable, channelInfo));
					}

					return Exp.ifElse(exp, //
							StringExpression.of(channelDisplayName), //
							StringExpression.of(channelDisplayName //
									+ " - " + getTranslation(parameter.bundle(), "relay.relayContactAlreadyUsed",
											componentsString)) //
					);
				};
				information.allRelays().forEach(relayInfo -> {
					field.addOption(buildOptionGroup(relayInfo.id(), relayInfo.getDisplayName()) //
							.addOptions(relayInfo.channels(), (channelInfo) -> buildOption(channelInfo.channel()) //
									.setTitleExpression(titleExpressionFunction.apply(relayInfo, channelInfo))
									.onlyIf(!channelInfo.usingComponents().isEmpty()
											|| !channelInfo.disabledReasons().isEmpty(),
											b -> b.setDisabledExpression(disabledExpressionFunction.apply(channelInfo))) //
									.build())
							.build());
				});
			});
		});
	}

	/**
	 * Creates a {@link AppDef} for a group of picking contacts from relays. Used to
	 * not pick contacts twice.
	 * 
	 * @param <APP>     the type of the app
	 * @param <PROP>    the type of the property
	 * @param <P>       the type of parameter
	 * @param phaseDefs the {@link AppDef AppDefs} of the relay contacts
	 * @return the {@link AppDef}
	 */
	@SafeVarargs
	public static <APP extends OpenemsApp, //
			PROP extends Nameable & Type<PROP, APP, P>, //
			P extends BundleProvider> AppDef<APP, PROP, P> phaseGroup(//
					PROP... phaseDefs //
	) {
		return phaseGroup(Map.of(), phaseDefs);
	}

	/**
	 * Creates a {@link AppDef} for a group of relay contacts that must be unique.
	 *
	 * @param <APP>            the type of the app
	 * @param <PROP>           the type of the property
	 * @param <P>              the type of parameter
	 * @param activeConditions optional active conditions for relay contacts;
	 *                         contacts without a condition are always active
	 * @param phaseDefs        the {@link AppDef AppDefs} of the relay contacts
	 * @return the {@link AppDef}
	 */
	@SafeVarargs
	public static <APP extends OpenemsApp, //
			PROP extends Nameable & Type<PROP, APP, P>, //
			P extends BundleProvider> AppDef<APP, PROP, P> phaseGroup(//
					Map<PROP, BooleanExpression> activeConditions, //
					PROP... phaseDefs //
	) {
		return AppDef.copyOfGeneric(defaultDef(), def -> {
			def.setField(JsonFormlyUtil::buildFieldGroupFromNameable, (app, _, l, parameter, field) -> {
				final var propertyToShowError = Arrays.stream(phaseDefs) //
						.filter(phaseDef -> !activeConditions.containsKey(phaseDef)) //
						.reduce((_, last) -> last) //
						.orElse(phaseDefs[phaseDefs.length - 1]);

				for (var phaseDef : phaseDefs) {
					final var currentContact = activeConditions.containsKey(phaseDef) //
							? activeConditions.get(phaseDef).ifElse(Exp.currentModelValue(phaseDef), //
									Exp.dynamic("null"))//
							: Exp.currentModelValue(phaseDef);
					final var otherContactValues = Exp//
							.array(Arrays.stream(phaseDefs).filter(t -> t != phaseDef)
									.map(t -> activeConditions.containsKey(t)//
											? activeConditions.get(t).ifElse(Exp.currentModelValue(t), //
													Exp.dynamic("null"))//
											: Exp.currentModelValue(t))
									.toArray(Variable[]::new)) //
							.filter(Variable::notNull);

					final var expression = currentContact.isNull()//
							.or(otherContactValues.every(currentContact::notEqual));
					final var errorMessage = getTranslation(parameter.bundle(), "relay.duplicatedRelayContactSelected");
					field.setCustomValidation(phaseDef.name() + "_VALIDATION", expression,
							StringExpression.of(errorMessage), propertyToShowError);
				}
				field.setFieldGroup(Arrays.stream(phaseDefs) //
						.map(type -> {
							final var relayField = type.def().getField().get(app, type, l, parameter).build();
							if (!activeConditions.isEmpty() && type == propertyToShowError) {
								// Group errors must be visible even if this relay has not been touched.
								relayField.add("validation",
										JsonUtils.buildJsonObject().addProperty("show", true).build());
							}
							return relayField;
						}) //
						.collect(toJsonArray())) //
						.hideKey();
			});
		});
	}

	/**
	 * Checks if the given {@link DigitalOutput} is a Shelly component.
	 *
	 * @param component the component
	 * @return {@code true} if the component's service factory PID contains
	 *         {@code "shelly"}; {@code false} otherwise
	 */
	private static boolean isShelly(DigitalOutput component) {
		return StringUtils.containsIgnoreCase(component.serviceFactoryPid(), "shelly");
	}

	/**
	 * Creates an installation hint that is only shown if the selected output
	 * channel belongs to a Shelly component.
	 *
	 * @param <APP>         the type of the app
	 * @param outputChannel the selected relay output property
	 * @return the AppDef
	 */
	public static <APP extends OpenemsApp & ComponentUtilSupplier> AppDef<APP, Nameable, BundleProvider> shellyRelayHint(
			Nameable outputChannel) {

		return AppDef.copyOfGeneric(//
				CommonProps.<APP, Nameable, BundleProvider>installationHint((_, _, _, parameter) -> {
					return translate(parameter.bundle(), "relay.shellyRelayHint");
				}), def -> def //
						.setRequired(true) //
						.wrapField((app, _, l, _, field) -> {
							field.requireTrue(l);

							final var shellyIds = app.getComponentUtil().getEnabledComponentsOfType(DigitalOutput.class)
									.stream().filter(RelayProps::isShelly)
									.map(component -> Exp.staticValue(component.id())).toArray(Variable[]::new);
							final var shellyIdArray = Exp.array(shellyIds);

							final var currentValue = Exp.currentModelValue(outputChannel);

							final var selectedChannels = currentValue.isArray()
									.ifElse(currentValue, Exp.dynamic("[" + currentValue.variable() + "]")).asArray();

							field.onlyShowIf(selectedChannels.some(channel -> shellyIdArray //
									.includes(channel.orElse(Exp.staticValue("")).split("/").elementAt(0))));

						}));
	}

	private RelayProps() {
	}

}