package io.openems.edge.core.appmanager;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.osgi.service.component.annotations.ReferencePolicyOption;
import org.osgi.service.component.annotations.ServiceScope;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventHandler;
import org.osgi.service.event.propertytypes.EventTopics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.common.utils.JsonUtils;
import io.openems.edge.app.ess.AppEssSingle;
import io.openems.edge.common.event.EdgeEventConstants;
import io.openems.edge.common.meta.Meta;
import io.openems.edge.common.meta.types.Environment;
import io.openems.edge.common.user.User;
import io.openems.edge.core.appmanager.jsonrpc.AddAppInstance;
import io.openems.edge.core.appmanager.validator.CheckCommercial100;
import io.openems.edge.core.appmanager.validator.CheckCommercial50Gen3;
import io.openems.edge.core.appmanager.validator.CheckCommercial92;
import io.openems.edge.core.appmanager.validator.CheckCommercial92Master;
import io.openems.edge.core.appmanager.validator.CheckHome;
import io.openems.edge.core.appmanager.validator.CheckableFactory;
import io.openems.edge.ess.api.ManagedSymmetricEss;

@Component(immediate = true, scope = ServiceScope.SINGLETON)
@EventTopics({ //
		EdgeEventConstants.TOPIC_CONFIG_UPDATE, //
})
public class ResolveEssSingleController implements Runnable, EventHandler {

	public static final String ESS_ID = "ess0";

	private static final List<String> SUPPORTED_SYSTEM_CHECKABLES = List.of(//
			CheckHome.COMPONENT_NAME, //
			CheckCommercial50Gen3.COMPONENT_NAME, //
			CheckCommercial92.COMPONENT_NAME, //
			CheckCommercial92Master.COMPONENT_NAME, //
			CheckCommercial100.COMPONENT_NAME //
	);

	private final Logger log = LoggerFactory.getLogger(ResolveEssSingleController.class);

	private final AppManagerImpl appManagerImpl;
	private final Meta meta;
	private final CheckableFactory checkableFactory;
	private final Executor delayedExecutor;

	private volatile ManagedSymmetricEss ess;
	private volatile OpenemsApp essSingleApp;
	private CompletableFuture<Void> task;

	/**
	 * Binds the {@link ManagedSymmetricEss} with id {@value #ESS_ID}.
	 *
	 * @param ess the {@link ManagedSymmetricEss} to bind
	 */
	@Reference(//
			cardinality = ReferenceCardinality.OPTIONAL, //
			policy = ReferencePolicy.DYNAMIC, //
			policyOption = ReferencePolicyOption.GREEDY, //
			target = "(&(id=" + ESS_ID + ")(enabled=true))" //
	)
	public void bindEss(ManagedSymmetricEss ess) {
		this.ess = ess;
		this.trigger();
	}

	/**
	 * Unbinds the {@link ManagedSymmetricEss}.
	 *
	 * @param ess the {@link ManagedSymmetricEss} to unbind
	 */
	public void unbindEss(ManagedSymmetricEss ess) {
		if (this.ess == ess) {
			this.ess = null;
		}
	}

	/**
	 * Binds a {@link OpenemsApp}.
	 *
	 * @param app the {@link OpenemsApp} to bind
	 */
	@Reference(//
			cardinality = ReferenceCardinality.MULTIPLE, //
			policy = ReferencePolicy.DYNAMIC, //
			policyOption = ReferencePolicyOption.GREEDY //
	)
	public void bindApp(OpenemsApp app) {
		if (AppEssSingle.APP_ID.equals(app.getAppId())) {
			this.essSingleApp = app;
			this.trigger();
		}
	}

	/**
	 * Unbinds a {@link OpenemsApp}.
	 *
	 * @param app the {@link OpenemsApp} to unbind
	 */
	public void unbindApp(OpenemsApp app) {
		if (this.essSingleApp == app) {
			this.essSingleApp = null;
		}
	}

	public ResolveEssSingleController(//
			AppManager appManagerImpl, //
			Meta meta, //
			CheckableFactory checkableFactory, //
			Executor delayedExecutor //
	) {
		super();
		this.appManagerImpl = (AppManagerImpl) appManagerImpl;
		this.meta = meta;
		this.checkableFactory = checkableFactory;
		this.delayedExecutor = delayedExecutor;
	}

	@Activate
	public ResolveEssSingleController(//
			@Reference AppManager appManagerImpl, //
			@Reference Meta meta, //
			@Reference CheckableFactory checkableFactory //
	) {
		this(appManagerImpl, meta, checkableFactory, CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS));
	}

	@Deactivate
	private void deactivate() {
		final var activeTask = this.task;
		if (activeTask != null) {
			activeTask.cancel(false);
		}
	}

	@Override
	public void handleEvent(Event event) {
		if (EdgeEventConstants.TOPIC_CONFIG_UPDATE.equals(event.getTopic())) {
			this.trigger();
		}
	}

	private synchronized void trigger() {
		if (!this.shouldInstall()) {
			return;
		}

		final var activeTask = this.task;
		if (activeTask != null) {
			activeTask.cancel(false);
		}

		this.task = CompletableFuture.runAsync(this::run, this.delayedExecutor);
	}

	private synchronized boolean shouldInstall() {
		if (this.ess == null || this.essSingleApp == null) {
			return false;
		}

		if (this.meta.getEnvironment() != Environment.BETA) {
			return false;
		}

		if (!this.isSupportedSystem()) {
			return false;
		}

		return this.appManagerImpl.getInstantiatedApps().stream() //
				.noneMatch(t -> AppEssSingle.APP_ID.equals(t.appId));
	}

	private boolean isSupportedSystem() {
		for (final var checkableName : SUPPORTED_SYSTEM_CHECKABLES) {
			try (final var checkable = this.checkableFactory.useCheckable(checkableName)) {
				if (checkable != null && checkable.check()) {
					return true;
				}
			} catch (Exception e) {
				this.log.warn("Failed to run checkable '{}'", checkableName, e);
			}
		}
		return false;
	}

	@Override
	public void run() {
		if (!this.shouldInstall()) {
			return;
		}

		this.log.info("Installing '{}' for '{}'", AppEssSingle.APP_ID, ESS_ID);
		try {
			this.appManagerImpl.handleAddAppInstanceRequest(User.INTERNAL, //
					new AddAppInstance.Request(//
							AppEssSingle.APP_ID, //
							null, //
							null, //
							JsonUtils.buildJsonObject() //
									.addProperty(AppEssSingle.Property.ESS_ID.name(), ESS_ID) //
									.build()), //
					true);
		} catch (Exception e) {
			this.log.error("Installation of '{}' for '{}' failed", AppEssSingle.APP_ID, ESS_ID, e);
		}
	}

}
