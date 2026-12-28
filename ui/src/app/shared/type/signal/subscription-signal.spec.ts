import { DestroyRef } from "@angular/core";
import { Websocket } from "../../service/websocket";
import { SubscriptionSignal, subscriptionSignal } from "./subscription-signal";

class FakeDestroyRef extends DestroyRef {
    public override destroyed = false;
    private callbacks = new Set<() => void>();

    public override onDestroy(callback: () => void): () => void {
        this.callbacks.add(callback);
        return () => this.callbacks.delete(callback);
    }

    public destroy(): void {
        this.destroyed = true;
        this.callbacks.forEach((callback) => callback());
    }
}

describe("subscriptionSignal", () => {
    const websocket = {} as Websocket;
    let send: jasmine.Spy<(websocket: Websocket, subscribe: boolean) => Promise<unknown>>;
    let sut: SubscriptionSignal<{ payload: string }>;
    let owner: FakeDestroyRef;

    beforeEach(() => {
        send = jasmine.createSpy("send").and.resolveTo({});
        sut = subscriptionSignal(send);
        owner = new FakeDestroyRef();
    });

    it("subscribes once and updates state on notifications", async () => {
        expect(sut().status).toBe("unsubscribed");

        const first = sut.subscribe(websocket, owner);
        const second = sut.subscribe(websocket, owner);
        expect(sut().status).toBe("subscribing");

        await Promise.all([first, second]);
        await sut.subscribe(websocket, owner);

        expect(send).toHaveBeenCalledOnceWith(websocket, true);
        expect(sut()).toEqual(jasmine.objectContaining({ status: "subscribed", value: null }));

        sut.handle({ payload: "first" });
        expect(sut()).toEqual(jasmine.objectContaining({ status: "subscribed", value: { payload: "first" } }));
    });

    it("sets failed state on error and retries on next subscribe", async () => {
        spyOn(console, "warn");
        const error = new Error("Edge is not connected");
        send.and.rejectWith(error);

        await sut.subscribe(websocket, owner);
        expect(sut()).toEqual(jasmine.objectContaining({ status: "failed", error }));

        send.and.resolveTo({});
        await sut.subscribe(websocket, owner);
        expect(send).toHaveBeenCalledTimes(2);
        expect(sut().status).toBe("subscribed");
    });

    it("unsubscribes, resets state, and ignores notifications while unsubscribed", async () => {
        await sut.unsubscribe(websocket);
        expect(send).not.toHaveBeenCalled();

        await sut.subscribe(websocket, owner);
        sut.handle({ payload: "first" });

        await sut.unsubscribe(websocket);
        sut.handle({ payload: "late" });

        expect(send).toHaveBeenCalledWith(websocket, false);
        expect(sut().status).toBe("unsubscribed");
    });

    it("unsubscribes automatically once all owners are destroyed", async () => {
        const otherOwner = new FakeDestroyRef();
        await sut.subscribe(websocket, owner);
        await sut.subscribe(websocket, otherOwner);

        owner.destroy();
        expect(sut().status).toBe("subscribed");

        otherOwner.destroy();
        expect(sut().status).toBe("unsubscribed");
        expect(send).toHaveBeenCalledWith(websocket, false);
    });

    it("resubscribes when active and resets stale value, and is a no-op while unsubscribed", async () => {
        await sut.resubscribe(websocket);
        expect(send).not.toHaveBeenCalled();

        await sut.subscribe(websocket, owner);
        sut.handle({ payload: "stale" });
        expect(sut()).toEqual(jasmine.objectContaining({ status: "subscribed", value: { payload: "stale" } }));

        await sut.resubscribe(websocket);
        expect(send).toHaveBeenCalledTimes(2);
        expect(sut()).toEqual(jasmine.objectContaining({ status: "subscribed", value: null }));

        sut.handle({ payload: "fresh" });
        expect(sut()).toEqual(jasmine.objectContaining({ status: "subscribed", value: { payload: "fresh" } }));
    });
});
