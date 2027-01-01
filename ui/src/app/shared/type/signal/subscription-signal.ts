import { computed, DestroyRef, Signal, signal, untracked } from "@angular/core";
import { Websocket } from "../../service/websocket";

type SubscriptionStatus<T> =
    | { status: "unsubscribed" }
    | { status: "subscribing"; request: Promise<void> }
    | { status: "subscribed"; value: T | null }
    | { status: "failed"; error: Error };

/**
 * Lifecycle of a server-side subscription together with the latest received notification.
 *
 * A notification can arrive before the response to the subscribe request; it confirms the subscription as well.
 * {@link lastUpdated} is the time of the latest state change, e.g. the latest received notification.
 */
export type SubscriptionState<T> = SubscriptionStatus<T> & { lastUpdated: Date };

export type SubscriptionSignal<T> = Signal<SubscriptionState<T>> & {
    /**
     * Subscribes once: concurrent and later calls share the first request. After a failed request the next call tries
     * again. Never rejects, the outcome is available via the signal.
     *
     * Unsubscribes automatically once the owners of all calls are destroyed.
     *
     * @param websocket The Websocket
     * @param owner The DestroyRef of the caller, e.g. `inject(DestroyRef)` of a component
     */
    subscribe(websocket: Websocket, owner: DestroyRef): Promise<void>;

    /**
     * Re-sends the subscribe request when the subscription currently has active owners (e.g. after a websocket
     * reconnect), resetting the stale value until a fresh notification arrives. Does nothing while unsubscribed. Never
     * rejects.
     *
     * @param websocket The Websocket
     */
    resubscribe(websocket: Websocket): Promise<void>;

    /**
     * Unsubscribes and forgets the latest notification. Answers of pending subscribe requests are ignored. Never
     * rejects.
     *
     * @param websocket The Websocket
     */
    unsubscribe(websocket: Websocket): Promise<void>;

    /**
     * Handles a received notification. Ignored while unsubscribed.
     *
     * @param value The params of the notification
     */
    handle(value: T): void;

    /** Returns a read-only signal of the state, without {@link subscribe}, {@link unsubscribe} and {@link handle}. */
    asReadonly(): Signal<SubscriptionState<T>>;
};

/**
 * Creates a signal that holds the subscription state and the latest notification of a server-side subscription.
 *
 * @param send Sends the subscribe (`true`) or unsubscribe (`false`) request
 * @returns The signal
 */
export function subscriptionSignal<T>(
    send: (websocket: Websocket, subscribe: boolean) => Promise<unknown>,
): SubscriptionSignal<T> {
    const state = signal<SubscriptionState<T>>({ status: "unsubscribed", lastUpdated: new Date() });
    const set = (status: SubscriptionStatus<T>) => state.set({ ...status, lastUpdated: new Date() });
    const owners = new Map<DestroyRef, () => void>();

    const unsubscribe = async (websocket: Websocket): Promise<void> => {
        owners.forEach((unregister) => unregister());
        owners.clear();

        const previousStatus = untracked(state).status;
        if (previousStatus === "unsubscribed") {
            return;
        }
        set({ status: "unsubscribed" });
        if (previousStatus === "failed") {
            return;
        }
        try {
            await send(websocket, false);
        } catch (reason) {
            console.warn(reason);
        }
    };

    const startSubscribe = (websocket: Websocket): Promise<void> => {
        let request: Promise<void> | null = null;
        request = (async () => {
            let next: SubscriptionStatus<T> = { status: "subscribed", value: null };
            try {
                await send(websocket, true);
            } catch (reason) {
                console.warn(reason);
                next = {
                    status: "failed",
                    error: reason instanceof Error ? reason : new Error(String(reason)),
                };
            }
            const latest = untracked(state);
            if (latest.status === "subscribing" && latest.request === request) {
                set(next);
            }
        })();

        set({ status: "subscribing", request });
        return request;
    };

    const subscribe = (websocket: Websocket, owner: DestroyRef): Promise<void> => {
        if (owner.destroyed) {
            return Promise.resolve();
        }
        if (!owners.has(owner)) {
            owners.set(
                owner,
                owner.onDestroy(() => {
                    owners.delete(owner);
                    if (owners.size === 0) {
                        void unsubscribe(websocket);
                    }
                }),
            );
        }

        const current = untracked(state);
        if (current.status === "subscribing") {
            return current.request;
        }
        if (current.status === "subscribed") {
            return Promise.resolve();
        }

        return startSubscribe(websocket);
    };

    const resubscribe = (websocket: Websocket): Promise<void> => {
        if (owners.size === 0 || untracked(state).status === "unsubscribed") {
            return Promise.resolve();
        }
        return startSubscribe(websocket);
    };

    const handle = (value: T): void => {
        if (untracked(state).status !== "unsubscribed") {
            set({ status: "subscribed", value });
        }
    };

    return Object.assign(
        computed(() => state()),
        { subscribe, resubscribe, unsubscribe, handle, asReadonly: () => state.asReadonly() },
    );
}
