package io.openems.edge.common.jsonapi;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.jscalendar.AddTask;
import io.openems.common.jscalendar.DeleteTask;
import io.openems.common.jscalendar.GetAllTasks;
import io.openems.common.jscalendar.GetOneTasks;
import io.openems.common.jscalendar.GetTask;
import io.openems.common.jscalendar.JSCalendar;
import io.openems.common.jscalendar.JSCalendar.Tasks;
import io.openems.common.jscalendar.UpdateTask;
import io.openems.common.jsonrpc.request.UpdateComponentConfigRequest;
import io.openems.common.jsonrpc.serialization.EmptyObject;
import io.openems.common.jsonrpc.serialization.JsonSerializer;
import io.openems.common.jsonrpc.type.UpdateComponentConfig;
import io.openems.common.session.Role;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.user.User;
import io.openems.edge.common.userevent.StoredUserEvent;
import io.openems.edge.common.userevent.manager.UserEventManager;

// CHECKSTYLE:OFF
public class JSCalendarApi {
	// CHECKSTYLE:ON

	private JSCalendarApi() {
	}

	/**
	 * Adds Request Handlers to {@link JsonApiBuilder} for {@link JSCalendar}
	 * operations.
	 *
	 * @param <PAYLOAD>         the type of the Payload
	 * @param builder           the {@link JsonApiBuilder}
	 * @param payloadSerializer a {@link JsonSerializer} for the Payload
	 * @param tasksSupplier     a {@link Supplier} for {@link JSCalendar.Tasks}
	 * @param storeHandler      a {@link EventStoreHandler} for storing events
	 */
	public static <PAYLOAD> void buildJsonApiRoutes(JsonApiBuilder builder, JsonSerializer<PAYLOAD> payloadSerializer,
			Supplier<JSCalendar.Tasks<PAYLOAD>> tasksSupplier, EventStoreHandler<PAYLOAD> storeHandler) {
		buildJsonApiRoutes(builder, payloadSerializer, tasksSupplier, storeHandler, true);
	}

	/**
	 * Adds Request Handlers to {@link JsonApiBuilder} for {@link JSCalendar}
	 * operations.
	 * 
	 * @param <PAYLOAD>         the type of the Payload
	 * @param builder           the {@link JsonApiBuilder}
	 * @param payloadSerializer a {@link JsonSerializer} for the Payload
	 * @param tasksSupplier     a {@link Supplier} for {@link JSCalendar.Tasks}
	 * @param storeHandler      a {@link EventStoreHandler} for storing events
	 * @param addGetOneTasks    whether to add the GetOneTasks handler
	 */
	public static <PAYLOAD> void buildJsonApiRoutes(JsonApiBuilder builder, JsonSerializer<PAYLOAD> payloadSerializer,
			Supplier<JSCalendar.Tasks<PAYLOAD>> tasksSupplier, EventStoreHandler<PAYLOAD> storeHandler,
			boolean addGetOneTasks) {
		builder.handleRequest(new AddTask<PAYLOAD>(payloadSerializer), def -> {
			def.setGuards(EdgeGuards.roleIsAtleast(Role.OWNER));
		}, call -> {
			var newTask = call.getRequest().task();
			var updatedTasks = tasksSupplier.get().withAddedTask(newTask);
			storeHandler.storeEvents(payloadSerializer, call.get(EdgeKeys.USER_KEY), updatedTasks);
			return new AddTask.Response(newTask.uid());
		});

		builder.handleRequest(new UpdateTask<PAYLOAD>(payloadSerializer), def -> {
			def.setGuards(EdgeGuards.roleIsAtleast(Role.OWNER));
		}, call -> {
			var updatedTask = call.getRequest().task();
			var updatedTasks = tasksSupplier.get().withUpdatedTask(updatedTask);
			storeHandler.storeEvents(payloadSerializer, call.get(EdgeKeys.USER_KEY), updatedTasks);
			return EmptyObject.INSTANCE;
		});

		builder.handleRequest(new DeleteTask(), def -> {
			def.setGuards(EdgeGuards.roleIsAtleast(Role.OWNER));
		}, call -> {
			var uidToRemove = call.getRequest().uid();
			var updatedTasks = tasksSupplier.get().withRemovedTask(uidToRemove);
			storeHandler.storeEvents(payloadSerializer, call.get(EdgeKeys.USER_KEY), updatedTasks);
			return EmptyObject.INSTANCE;
		});

		builder.handleRequest(new GetTask<PAYLOAD>(payloadSerializer), def -> {
			def.setGuards(EdgeGuards.roleIsAtleast(Role.GUEST));
		}, call -> {
			var uid = call.getRequest().uid();
			var task = tasksSupplier.get().tasks.stream()//
					.filter(t -> t.uid().equals(uid))//
					.collect(Collectors.collectingAndThen(Collectors.toList(), list -> {
						if (list.size() != 1) {
							throw new IllegalStateException("Expected exactly one task, but found " + list.size());
						}
						return list.get(0);
					}));

			return new GetTask.Response<PAYLOAD>(task);
		});

		builder.handleRequest(new GetAllTasks<PAYLOAD>(payloadSerializer), def -> {
			def.setGuards(EdgeGuards.roleIsAtleast(Role.GUEST));
		}, _ -> {
			return new GetAllTasks.Response<PAYLOAD>(tasksSupplier.get().tasks);
		});

		if (addGetOneTasks) {
			builder.handleRequest(new GetOneTasks<PAYLOAD>(payloadSerializer), def -> {
				def.setGuards(EdgeGuards.roleIsAtleast(Role.GUEST));
			}, call -> {
				var from = call.getRequest().from();
				var to = call.getRequest().to();
				var oneTasks = tasksSupplier.get().getOneTasksBetween(from, to);
				return new GetOneTasks.Response<PAYLOAD>(oneTasks);
			});
		}
	}

	/**
	 * Interface for handling the storage of user events. Implementations of this
	 * interface should define how user events are stored, e.g., in a database or
	 * in-memory.
	 *
	 * @param <PAYLOAD> The type of the payload associated with the user event.
	 */
	public interface EventStoreHandler<PAYLOAD> {
		/**
		 * Stores the given tasks for the specified user using the provided payload
		 * serializer.
		 *
		 * @param payloadSerializer The serializer used to serialize the payload.
		 * @param user              The user associated with the tasks.
		 * @param tasks             The tasks to be stored.
		 */
		void storeEvents(JsonSerializer<PAYLOAD> payloadSerializer, User user, Tasks<PAYLOAD> tasks)
				throws OpenemsError.OpenemsNamedException;
	}

	/**
	 * An implementation of the EventStoreHandler interface that stores user events
	 * in an OSGi configuration. This class uses the guarded
	 * {@link ComponentManager#handleUpdateComponentConfigRequestGuarded} method to
	 * update the configuration with the new tasks; the user who made the change and
	 * the timestamp are recorded as part of that update.
	 *
	 * @param <PAYLOAD> The type of the payload associated with the user event.
	 */
	public static class OsgiEventStoreHandler<PAYLOAD> implements EventStoreHandler<PAYLOAD> {
		private final ComponentManager componentManager;
		private final String componentId;
		private final String propertyKey;

		public OsgiEventStoreHandler(ComponentManager componentManager, String componentId, String propertyKey) {
			this.componentManager = componentManager;
			this.componentId = componentId;
			this.propertyKey = propertyKey;
		}

		@Override
		public synchronized void storeEvents(JsonSerializer<PAYLOAD> payloadSerializer, User user, Tasks<PAYLOAD> tasks)
				throws OpenemsError.OpenemsNamedException {
			final var property = new UpdateComponentConfigRequest.Property(this.propertyKey,
					tasks.toJson(payloadSerializer).toString());
			this.componentManager.handleUpdateComponentConfigRequestGuarded(user,
					new UpdateComponentConfig.Request(this.componentId, List.of(property)));
		}
	}

	/**
	 * An implementation of the EventStoreHandler interface that stores user events
	 * in an OSGi configuration and informs the EventManager about changed events.
	 *
	 * <p>
	 * This class uses the guarded
	 * {@link ComponentManager#handleUpdateComponentConfigRequestGuarded} method to
	 * update the configuration with the new tasks (recording the user who made the
	 * change along with the timestamp) and informs the event manager about changed
	 * events.
	 */
	public static class EventManagerStoreHandler extends OsgiEventStoreHandler<StoredUserEvent.GenericPayload> {
		private final UserEventManager<?, ?, ?> eventManager;

		public EventManagerStoreHandler(UserEventManager<?, ?, ?> eventManager, ComponentManager componentManager,
				String componentId, String propertyKey) {
			super(componentManager, componentId, propertyKey);
			this.eventManager = eventManager;
		}

		@Override
		public synchronized void storeEvents(JsonSerializer<StoredUserEvent.GenericPayload> payloadSerializer,
				User user, Tasks<StoredUserEvent.GenericPayload> tasks) throws OpenemsError.OpenemsNamedException {
			super.storeEvents(payloadSerializer, user, tasks);
			this.eventManager.setStoredEventsByJsCalendar(tasks.tasks);
		}
	}
}
