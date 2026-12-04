package io.openems.edge.core.componentmanager;

import static io.openems.common.utils.StreamUtils.dictionaryToStream;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Dictionary;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.stream.Collectors;

import org.osgi.framework.BundleContext;
import org.osgi.framework.InvalidSyntaxException;
import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.cm.ConfigurationEvent;
import org.osgi.service.cm.ConfigurationListener;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.runtime.ServiceComponentRuntime;
import org.osgi.service.event.EventAdmin;
import org.osgi.service.metatype.MetaTypeService;
import org.osgi.service.metatype.annotations.Designate;

import com.google.gson.JsonNull;

import io.openems.common.OpenemsConstants;
import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.common.exceptions.OpenemsException;
import io.openems.common.jsonrpc.request.GetEdgeConfigRequest;
import io.openems.common.jsonrpc.request.UpdateComponentConfigRequest.Property;
import io.openems.common.jsonrpc.response.GetEdgeConfigResponse;
import io.openems.common.jsonrpc.type.CreateComponentConfig;
import io.openems.common.jsonrpc.type.DeleteComponentConfig;
import io.openems.common.jsonrpc.type.UpdateComponentConfig;
import io.openems.common.session.Role;
import io.openems.common.types.EdgeConfig;
import io.openems.common.utils.JsonUtils;
import io.openems.common.utils.StreamUtils;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ClockProvider;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.common.jsonapi.ComponentJsonApi;
import io.openems.edge.common.jsonapi.EdgeGuards;
import io.openems.edge.common.jsonapi.JsonApiBuilder;
import io.openems.edge.common.user.User;
import io.openems.edge.core.componentmanager.tracker.TrackedComponentsView;

@Designate(ocd = Config.class, factory = false)
@Component(//
		name = ComponentManager.SINGLETON_SERVICE_PID, //
		immediate = true, //
		property = { //
				"enabled=true" //
		})
public class ComponentManagerImpl extends AbstractOpenemsComponent
		implements ComponentManager, OpenemsComponent, ConfigurationListener, ComponentJsonApi {

	private final List<ComponentManagerWorker> workers = new ArrayList<>();
	private final EdgeConfigWorker edgeConfigWorker;

	protected BundleContext bundleContext;

	@Reference
	private TrackedComponentsView components;

	@Reference(cardinality = ReferenceCardinality.OPTIONAL)
	private volatile ClockProvider clockProvider = null;

	@Reference
	protected MetaTypeService metaTypeService;

	@Reference
	protected ConfigurationAdmin cm;

	@Reference
	protected EventAdmin eventAdmin;

	@Reference
	protected ServiceComponentRuntime serviceComponentRuntime;

	public ComponentManagerImpl() {
		super(//
				OpenemsComponent.ChannelId.values(), //
				ComponentManager.ChannelId.values() //
		);
		this.edgeConfigWorker = new EdgeConfigWorker(this);
		this.workers.add(new OsgiValidateWorker(this));
		this.workers.add(new OutOfMemoryHeapDumpWorker(this));
		this.workers.add(new DefaultConfigurationWorker(this));
		this.workers.add(this.edgeConfigWorker);
	}

	@Activate
	private void activate(ComponentContext componentContext, BundleContext bundleContext) {
		super.activate(componentContext, SINGLETON_COMPONENT_ID, SINGLETON_SERVICE_PID, true);
		this.bundleContext = bundleContext;

		for (ComponentManagerWorker worker : this.workers) {
			worker.activate(this.id());
		}

		OpenemsComponent.validateSingleton(this.cm, SINGLETON_SERVICE_PID, SINGLETON_COMPONENT_ID);
	}

	@Modified
	private void modified(ComponentContext componentContext, BundleContext bundleContext) {
		super.modified(componentContext, SINGLETON_COMPONENT_ID, SINGLETON_SERVICE_PID, true);
		this.bundleContext = bundleContext;

		for (ComponentManagerWorker worker : this.workers) {
			worker.modified(this.id());
		}

		OpenemsComponent.validateSingleton(this.cm, SINGLETON_SERVICE_PID, SINGLETON_COMPONENT_ID);
	}

	@Override
	@Deactivate
	protected void deactivate() {
		super.deactivate();

		for (ComponentManagerWorker worker : this.workers) {
			worker.deactivate();
		}
	}

	@Override
	public Map<String, Object> getComponentProperties(String componentId) {
		Configuration config;
		try {
			config = this.getExistingConfigForId(componentId);
		} catch (OpenemsNamedException e) {
			return emptyMap();
		}

		if (config == null) {
			return emptyMap();
		}
		final var props = config.getProperties();
		if (props == null) {
			return emptyMap();
		}

		return StreamUtils.dictionaryToStream(props) //
				.collect(Collectors.toMap(Entry::getKey, Entry::getValue));
	}

	@Override
	public List<OpenemsComponent> getEnabledComponents() {
		return this.components.getEnabledComponents();
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends OpenemsComponent> List<T> getEnabledComponentsOfType(Class<T> clazz) {
		return this.components.getEnabledComponents().stream() //
				.filter(component -> clazz.isAssignableFrom(component.getClass())) //
				.map(component -> (T) component) //
				.toList();
	}

	@Override
	public List<OpenemsComponent> getAllComponents() {
		return this.components.getAllComponents();
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends OpenemsComponent> T getComponent(String componentId) throws OpenemsNamedException {
		return this.components.getComponentById(componentId) //
				.filter(OpenemsComponent::isEnabled) //
				.map(component -> (T) component) //
				.orElseThrow(() -> OpenemsError.EDGE_NO_COMPONENT_WITH_ID.exception(componentId));
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends OpenemsComponent> T getPossiblyDisabledComponent(String componentId)
			throws OpenemsNamedException {
		return this.components.getComponentById(componentId) //
				.map(component -> (T) component) //
				.orElseThrow(() -> OpenemsError.EDGE_NO_COMPONENT_WITH_ID.exception(componentId));
	}

	@Override
	public String debugLog() {
		final List<String> logs = new ArrayList<>();
		for (ComponentManagerWorker worker : this.workers) {
			var message = worker.debugLog();
			if (message != null) {
				logs.add(message);
			}
		}
		if (logs.isEmpty()) {
			return null;
		}
		return String.join("|", logs);
	}

	@Override
	public void buildJsonApiRoutes(JsonApiBuilder builder) {
		builder.handleRequest(GetEdgeConfigRequest.METHOD, //
				endpoint -> endpoint.setDescription("""
						Handles a GetEdgeConfigRequest.
						""") //
						.setGuards(EdgeGuards.roleIsAtleast(Role.GUEST)),
				t -> this.handleGetEdgeConfigRequest(GetEdgeConfigRequest.from(t.getRequest())));
	}

	/**
	 * Handles a {@link GetEdgeConfigRequest}.
	 *
	 * @param request the {@link GetEdgeConfigRequest}
	 * @return the Future JSON-RPC Response
	 * @throws OpenemsNamedException on error
	 */
	private GetEdgeConfigResponse handleGetEdgeConfigRequest(GetEdgeConfigRequest request) {
		var config = this.getEdgeConfig();
		return new GetEdgeConfigResponse(request.getId(), config);
	}

	private Configuration getConfigurationForComponentOrSingleton(String componentId, String factoryPid)
			throws OpenemsNamedException {
		final Configuration config;
		if (componentId != null) {
			// Normal OpenEMS Component with ID.
			// Check that there is currently no Component with the same ID.
			List<Configuration> configs;
			try {
				configs = this.listConfigurations(componentId);
			} catch (IOException | InvalidSyntaxException e) {
				throw OpenemsError.GENERIC.exception("Unable to list configurations for ID [" + componentId + "]. "
						+ e.getClass().getSimpleName() + ": " + e.getMessage());
			}
			if (!configs.isEmpty()) {
				throw new OpenemsException("A Component with id [" + componentId + "] is already existing!");
			}
			try {
				config = this.cm.createFactoryConfiguration(factoryPid, null);
			} catch (IOException e) {
				throw OpenemsError.GENERIC.exception("Unable create Configuration for Factory-ID [" + factoryPid + "]. "
						+ e.getClass().getSimpleName() + ": " + e.getMessage());
			}

		} else {
			// Singleton?
			try {
				config = this.cm.getConfiguration(factoryPid, null);
			} catch (IOException e) {
				throw OpenemsError.GENERIC.exception("Unable to get Configurations for Factory-PID [" + factoryPid
						+ "]. " + e.getClass().getSimpleName() + ": " + e.getMessage());
			}
			if (config.getProperties() != null) {
				throw new OpenemsException("A Singleton Component for PID [" + factoryPid + "] is already existing!");
			}
		}
		return config;
	}

	@Override
	public void handleCreateComponentConfigRequestNonGuarded(User user, CreateComponentConfig.Request request)
			throws OpenemsNamedException {
		// Get Component-ID from Request
		final var componentId = request.getComponentId();

		final var config = this.getConfigurationForComponentOrSingleton(componentId, request.factoryPid());

		// Create map with configuration attributes
		Dictionary<String, Object> properties = new Hashtable<>();
		for (Property property : request.properties()) {
			var value = JsonUtils.getAsBestType(property.value());
			if (value instanceof Object[] os && os.length == 0) {
				value = new String[0];
			}
			properties.put(property.name(), value);
		}

		// Update Configuration
		try {
			this.applyConfiguration(user, config, properties);
		} catch (IOException | IllegalArgumentException e) {
			throw OpenemsError.EDGE_UNABLE_TO_CREATE_CONFIG.exception(request.factoryPid(), e.getMessage());
		}
	}

	@Override
	public void handleUpdateComponentConfigRequestNonGuarded(User user, UpdateComponentConfig.Request request)
			throws OpenemsNamedException {
		final var config = this.getExistingConfigForId(request.componentId());

		// Create map with changed configuration attributes
		var properties = config.getProperties();
		if (properties == null) {
			throw OpenemsError.EDGE_UNABLE_TO_APPLY_CONFIG.exception(request.componentId(),
					config.getPid() + ": Properties is 'null'");
		}

		// Reset Target-Properties to avoid missing old references
		for (var property : getResetTargetProperties(properties, request.properties())) {
			properties.put(property, "(enabled=true)");
		}

		for (Property property : request.properties()) {
			// do not allow certain properties to be updated, like pid and service.pid
			if (!EdgeConfig.ignorePropertyKey(property.name())) {
				var jValue = property.value();
				if (jValue == null || jValue == JsonNull.INSTANCE) {
					// Remove NULL property
					properties.remove(property.name());
				} else {
					// Add updated Property
					var value = JsonUtils.getAsBestType(property.value());
					if (value instanceof Object[] os && os.length == 0) {
						value = new String[0];
					}
					properties.put(property.name(), value);
				}
			}
		}

		// Update Configuration
		try {
			this.applyConfiguration(user, config, properties);
		} catch (IOException e) {
			throw OpenemsError.EDGE_UNABLE_TO_APPLY_CONFIG.exception(request.componentId(), e.getMessage());
		}
	}

	/**
	 * Finds properties with depending '.target' properties, like 'battery.id' and
	 * 'battery.target'. If such a ID-Property should be updated (via
	 * UpdateComponentConfig.Request), the corresponding Target-Property is returned
	 * in the list and later reset to "(enabled=true)". In the Component this
	 * triggers Deactivate/Activate instead of Modified.
	 * 
	 * @param properties Properties of the existing configuration
	 * @param request    Properties of UpdateComponentConfig.Request
	 * @return list of Target-Properties that should be reset
	 */
	private static List<String> getResetTargetProperties(Dictionary<String, Object> properties,
			List<Property> request) {
		return dictionaryToStream(properties) //
				.map(Entry::getKey) //
				.filter(p -> p.endsWith(".target")) // e.g. 'battery.target'
				.filter(p -> {
					var base = p.substring(0, p.length() //
							- "target".length()) // keep the final dot, e.g. 'battery.'
							.toLowerCase(); // match case-insensitive
					return request.stream() //
							.map(Property::name) //
							// matches 'battery.id' but not 'batteryInverter.id'
							.anyMatch(n -> n.toLowerCase().startsWith(base));
				}) //
				.toList();
	}

	@Override
	public void handleDeleteComponentConfigRequestNonGuarded(User user, DeleteComponentConfig.Request request)
			throws OpenemsNamedException {
		final var config = this.getExistingConfigForId(request.componentId());
		try {
			config.delete();
		} catch (IOException e) {
			throw OpenemsError.EDGE_UNABLE_TO_DELETE_CONFIG.exception(request.componentId(), e.getMessage());
		}
	}

	/**
	 * Updates the Configuration from the given Properties and adds some meta
	 * information.
	 *
	 * @param user       the {@link User}
	 * @param config     the Configuration object
	 * @param properties the properties
	 * @throws IOException on error
	 */
	private void applyConfiguration(User user, Configuration config, Dictionary<String, Object> properties)
			throws IOException {
		String lastChangeBy;
		if (user != null) {
			lastChangeBy = user.getId() + ": " + user.getName();
		} else {
			lastChangeBy = "UNDEFINED";
		}
		properties.put(OpenemsConstants.PROPERTY_LAST_CHANGE_BY, lastChangeBy);
		properties.put(OpenemsConstants.PROPERTY_LAST_CHANGE_AT,
				LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString());
		config.update(properties);
		this.edgeConfigWorker.applyWrittenConfiguration(config.getPid());
	}

	/**
	 * Gets the ConfigAdmin Configuration for the OpenEMS Component with the given
	 * Component-ID.
	 *
	 * @param componentId the Component-ID
	 * @return the Configuration
	 * @throws OpenemsNamedException on error
	 */
	protected Configuration getExistingConfigForId(String componentId) throws OpenemsNamedException {
		List<Configuration> configs;
		try {
			configs = this.listConfigurations(componentId);
		} catch (IOException | InvalidSyntaxException e) {
			throw OpenemsError.GENERIC.exception("Unable to list configurations for ID [" + componentId + "]. "
					+ e.getClass().getSimpleName() + ": " + e.getMessage());
		}

		if (configs.isEmpty()) {
			// Maybe this is a Singleton?
			var factoryPid = this.getComponent(componentId).serviceFactoryPid();
			try {
				return this.cm.getConfiguration(factoryPid, null);
			} catch (IOException e) {
				throw OpenemsError.GENERIC.exception(
						"Unable to get Singleton-Component Configuration for ID [" + componentId + "], Factory-PID ["
								+ factoryPid + "]. " + e.getClass().getSimpleName() + ": " + e.getMessage());
			}
		}

		// Make sure we only have one config
		if (configs.size() > 1) {
			throw OpenemsError.EDGE_MULTIPLE_COMPONENTS_WITH_ID.exception(componentId);
		}
		return configs.getFirst();
	}

	/**
	 * Extends the ConfigurationAdmin 'listConfigurations' method by additionally
	 * searching through Factory default values.
	 *
	 * @param componentId the Component-ID
	 * @return a {@link List} of {@link Configuration Configurations}
	 * @throws InvalidSyntaxException on error
	 * @throws IOException            on error
	 */
	private List<Configuration> listConfigurations(String componentId) throws IOException, InvalidSyntaxException {
		var configs = this.cm.listConfigurations("(id=" + componentId + ")");

		if (configs == null) {
			return emptyList();
		}

		return List.of(configs);
	}

	@Override
	public synchronized EdgeConfig getEdgeConfig() {
		return this.edgeConfigWorker.getEdgeConfig();
	}

	@Override
	public String resolveFactoryPid(String componentId) {
		return this.getEdgeConfig().getComponent(componentId) //
				.map(EdgeConfig.Component::getFactoryId) //
				.orElse(null);
	}

	@Override
	public void configurationEvent(ConfigurationEvent event) {
		for (ComponentManagerWorker worker : this.workers) {
			worker.configurationEvent(event);
		}
	}

	@Override
	public Clock getClock() {
		final var clock = this.clockProvider;
		if (clock != null) {
			return clock.getClock();
		}
		return Clock.systemDefaultZone();
	}

	/**
	 * Checks if there are currently any duplicate component IDs.
	 * 
	 * @return true if there are duplicate components, false otherwise
	 */
	boolean hasDuplicates() {
		return this.components.hasDuplicates();
	}

	/**
	 * Gets a list of component IDs that have duplicates.
	 * 
	 * @return a list of component IDs that have duplicates, or an empty list if
	 *         there are no duplicates
	 */
	List<String> getDuplicateIds() {
		return this.components.getDuplicateIds();
	}

}
