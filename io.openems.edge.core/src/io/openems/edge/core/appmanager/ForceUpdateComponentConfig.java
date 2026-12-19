package io.openems.edge.core.appmanager;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

import org.osgi.framework.BundleContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.annotations.VisibleForTesting;
import com.google.gson.JsonObject;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.jsonrpc.request.UpdateComponentConfigRequest;
import io.openems.common.jsonrpc.type.CreateComponentConfig;
import io.openems.common.jsonrpc.type.UpdateComponentConfig;
import io.openems.common.session.Language;
import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.ServiceUtils;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.user.User;
import io.openems.edge.core.appmanager.dependency.Dependency;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentDef;
import io.openems.edge.core.appmanager.dependency.aggregatetask.ComponentProperties;
import io.openems.edge.core.appmanager.dependency.aggregatetask.SchedulerByCentralOrderAggregateTask;
import io.openems.edge.core.appmanager.dependency.aggregatetask.SchedulerByCentralOrderConfiguration.SchedulerComponent;
import io.openems.edge.core.appmanager.jsonrpc.UpdateAppInstance;

public class ForceUpdateComponentConfig implements Runnable {

	private static final Logger LOG = LoggerFactory.getLogger(ForceUpdateComponentConfig.class);

	private final BundleContext bundleContext;

	public ForceUpdateComponentConfig(BundleContext bundleContext) {
		super();
		this.bundleContext = bundleContext;
	}

	@Override
	public void run() {
		try (var appManagerService = ServiceUtils.useService(this.bundleContext, AppManager.class); //
				var appManagerUtilService = ServiceUtils.useService(this.bundleContext, AppManagerUtil.class); //
				var componentManagerService = ServiceUtils.useService(this.bundleContext, ComponentManager.class); //
				var schedulerTaskService = ServiceUtils.useService(this.bundleContext,
						SchedulerByCentralOrderAggregateTask.class)) {

			final var appManager = appManagerService.getService();
			final var appManagerUtil = appManagerUtilService.getService();
			final var componentManager = componentManagerService.getService();
			final var schedulerTask = schedulerTaskService.getService();

			if (appManager == null || appManagerUtil == null || componentManager == null) {
				LOG.warn("Unable to get references to AppManager and/or AppManagerUtil and/or ComponentManager!");
				return;
			}
			checkForceUpdating((AppManagerImpl) appManager, appManagerUtil, componentManager, schedulerTask);

		} catch (Exception e) {
			LOG.error("Could not force to update componentConfigs!", e);
		}
	}

	/**
	 * Checks the all components and properties in the appConfig if they should be
	 * updated and differ form the component in the EdgeConfig and if yes, it sends
	 * a updateComponentConfig request.
	 *
	 * @param appManagerImpl   the appManagerImpl
	 * @param appManagerUtil   the appManagerUtil
	 * @param componentManager the componentManager
	 */
	public static void checkForceUpdating(AppManagerImpl appManagerImpl, AppManagerUtil appManagerUtil,
			ComponentManager componentManager) {
		checkForceUpdating(appManagerImpl, appManagerUtil, componentManager, null);
	}

	/**
	 * Checks all components, properties, and scheduler entries in the appConfig if
	 * they should be updated and differ from the current configuration, and applies
	 * the necessary updates.
	 *
	 * @param appManagerImpl   the appManagerImpl
	 * @param appManagerUtil   the appManagerUtil
	 * @param componentManager the componentManager
	 * @param schedulerTask    the {@link SchedulerByCentralOrderAggregateTask}
	 *                         (nullable)
	 */
	public static void checkForceUpdating(AppManagerImpl appManagerImpl, AppManagerUtil appManagerUtil,
			ComponentManager componentManager, SchedulerByCentralOrderAggregateTask schedulerTask) {
		final var schedulerComponentsToForceAdd = new ArrayList<SchedulerComponent>();
		for (var instance : appManagerImpl.getInstantiatedApps()) {
			try {
				final var appConfig = appManagerUtil.getAppConfiguration(ConfigurationTarget.UPDATE, instance,
						Language.DEFAULT);

				for (var appInstance : appManagerUtil.getAppsWithDependencyTo(instance)) {
					appInstance.dependencies.forEach(dependency -> {
						checkDependencyPropertyForceUpdate(appManagerImpl, appManagerUtil, instance, appInstance,
								dependency);
					});
				}

				for (var component : appConfig.getComponents()) {
					checkConfigForceUpdate(componentManager, component);
				}

				final var schedulerConfig = appConfig.getConfiguration(SchedulerByCentralOrderAggregateTask.class);
				if (schedulerConfig != null) {
					schedulerConfig.componentOrder().stream() //
							.filter(SchedulerComponent::forceAddIfMissing) //
							.forEach(schedulerComponentsToForceAdd::add);
				}
			} catch (OpenemsError.OpenemsNamedException e) {
				LOG.error("Unable to get AppConfiguration", e);
			}
		}

		if (schedulerTask != null && !schedulerComponentsToForceAdd.isEmpty()) {
			try {
				schedulerTask.addMissingSchedulerComponents(User.INTERNAL, schedulerComponentsToForceAdd);
			} catch (OpenemsError.OpenemsNamedException e) {
				LOG.error("Failed to add missing scheduler components", e);
			}
		}
	}

	@VisibleForTesting
	static void checkConfigForceUpdate(ComponentManager componentManager, ComponentDef component) {
		var edgeConfigComponent = componentManager.getEdgeConfig().getComponent(component.id());

		if (edgeConfigComponent.isPresent()
				&& !edgeConfigComponent.get().getFactoryId().equals(component.factoryId())) {
			return;
		}

		if (!hasAnyForceUpdateProperty(component)) {
			return;
		}

		if (component.config().forceUpdateOrCreate() && edgeConfigComponent.isEmpty()) {
			final var props = mapToUpdateProperties(component.properties().values(), component.id(), component.alias());
			sendCreateComponentRequestAsInternalUser(component.id(), component.factoryId(), props, componentManager);
			return;
		}

		final var properties = new ArrayList<ComponentProperties.Property>();

		if (component.config().forceUpdateOrCreate()) {
			properties.addAll(component.properties().values());
		} else if (edgeConfigComponent.isPresent()) {
			properties.addAll(component.properties().values().stream() //
					.filter(ComponentProperties.Property::forceUpdate) //
					.toList());
		}

		final var isSameConfig = edgeConfigComponent //
				.filter(value -> ComponentUtilImpl.isSameConfigurationWithoutAlias(null,
						component.withProperties(new ComponentProperties(properties)), value)) //
				.isPresent();

		if (!isSameConfig) {
			final var props = mapToUpdateProperties(properties, component.id(),
					edgeConfigComponent.map(EdgeConfig.Component::getAlias) //
							.orElse(component.alias()));
			sendUpdateComponentConfigRequestAsInternalUser(component.id(), props, componentManager);
		}
	}

	private static List<UpdateComponentConfigRequest.Property> mapToUpdateProperties(//
			List<ComponentProperties.Property> properties, //
			String componentId, //
			String defaultAlias //
	) {
		return Stream.concat(//
				Stream.of(new UpdateComponentConfigRequest.Property("id", componentId),
						new UpdateComponentConfigRequest.Property("alias", defaultAlias)), //
				properties.stream() //
						.map(prop -> new UpdateComponentConfigRequest.Property(prop.name(), prop.value())) //
		).toList();
	}

	private static boolean hasAnyForceUpdateProperty(ComponentDef component) {
		return component.config().forceUpdateOrCreate()
				|| component.properties().values().stream().anyMatch(ComponentProperties.Property::forceUpdate);
	}

	private static void checkDependencyPropertyForceUpdate(AppManagerImpl appManagerImpl, AppManagerUtil appManagerUtil,
			OpenemsAppInstance instance, OpenemsAppInstance appInstance, Dependency dependency) {
		try {
			var dependencyAppConfig = appManagerUtil.getAppConfiguration(ConfigurationTarget.UPDATE, appInstance,
					Language.DEFAULT);

			final var dependencyDeclaration = dependencyAppConfig.dependencies().stream() //
					.filter(t -> t.key.equals(dependency.key)) //
					.findFirst().orElse(null);
			if (dependencyDeclaration == null) {
				return;
			}

			dependencyDeclaration.appConfigs.forEach(dependencyConfig -> {
				final var updatedProperties = instance.properties.deepCopy();

				var mustUpdate = false;
				for (var property : dependencyConfig.getProperties().values()) {
					if (property.forceUpdate()
							&& !Objects.equals(instance.properties.get(property.name()), property.value())) {
						updatedProperties.add(property.name(), property.value());
						mustUpdate = true;
					}
				}

				if (mustUpdate) {
					sendUpdateAppRequestAsInternalUser(instance.alias, instance.instanceId, updatedProperties,
							appManagerImpl);
				}
			});
		} catch (Exception e) {
			LOG.error("Unable to get AppConfiguration", e);
		}
	}

	private static void sendCreateComponentRequestAsInternalUser(//
			String componentId, //
			String factoryId, //
			List<UpdateComponentConfigRequest.Property> properties, //
			ComponentManager componentManager //
	) {
		try {
			componentManager.handleCreateComponentConfigRequestGuarded(User.INTERNAL, new CreateComponentConfig.Request(//
					factoryId, //
					properties));
			LOG.info("Creating component {}", componentId);
		} catch (OpenemsError.OpenemsNamedException e) {
			LOG.error("Failed to create component {}", componentId, e);
		}
	}

	private static void sendUpdateComponentConfigRequestAsInternalUser(//
			String componentId, //
			List<UpdateComponentConfigRequest.Property> properties, //
			ComponentManager componentManager //
	) {
		try {
			componentManager.handleUpdateComponentConfigRequestGuarded(User.INTERNAL, new UpdateComponentConfig.Request(//
					componentId, //
					properties));
			LOG.info("Updating the config of {}", componentId);
		} catch (OpenemsError.OpenemsNamedException e) {
			LOG.error("Failed to update the config of {}", componentId);
		}
	}

	private static void sendUpdateAppRequestAsInternalUser(//
			final String alias, //
			final UUID instanceId, //
			final JsonObject properties, //
			final AppManagerImpl appManagerImpl //
	) {
		try {
			appManagerImpl.handleUpdateAppInstanceRequest(User.INTERNAL,
					new UpdateAppInstance.Request(instanceId, alias, properties));
			LOG.info("Successfully updating the app {}", alias);
		} catch (OpenemsError.OpenemsNamedException e) {
			LOG.error("Failed to update the app {}", alias);
		}
	}
}
