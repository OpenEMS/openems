import { DestroyRef } from "@angular/core";
import { TestBed } from "@angular/core/testing";

import { JsonrpcResponseSuccess } from "../../jsonrpc/base";
import { GetPropertiesOfFactoryResponse } from "../../jsonrpc/response/getPropertiesOfFactoryResponse";
import { Websocket } from "../../shared";
import { Edge } from "./edge";
import { EdgeConfig } from "./edgeconfig";
import { DummyConfig } from "./edgeconfig.spec";

describe("Edge", () => {
    const websocketSpyObject = jasmine.createSpyObj<Websocket>("Websocket", ["sendRequest"]);

    let websocket: Websocket;
    beforeEach(() => {
        TestBed.configureTestingModule({
            providers: [{ provide: Websocket, useValue: websocketSpyObject }],
        });
        websocket = TestBed.inject(Websocket);
    });

    it("#getFactoryProperties", async () => {
        const edge = DummyConfig.dummyEdge({ version: "2024.6.1" });

        const dummmyFactory = new EdgeConfig.Factory("dummy.factory.id", "description");
        const dummyProperties: EdgeConfig.FactoryProperty[] = [new EdgeConfig.FactoryProperty()];

        websocketSpyObject.sendRequest.and.resolveTo(
            new JsonrpcResponseSuccess("", {
                payload: new GetPropertiesOfFactoryResponse("", {
                    factory: dummmyFactory,
                    properties: dummyProperties,
                }),
            }),
        );

        const [factory, properties] = await edge.getFactoryProperties(websocket, "dummy.factory.id");
        expect(factory).toBe(dummmyFactory);
        expect(properties).toBe(dummyProperties);
    });

    describe("#subscribeScheduleWithState", () => {
        const response = new JsonrpcResponseSuccess("", { payload: {} });
        let edge: Edge;
        let owner: DestroyRef;
        let statefulWebsocket: jasmine.SpyObj<Websocket>;

        beforeEach(() => {
            owner = TestBed.inject(DestroyRef);
            statefulWebsocket = jasmine.createSpyObj<Websocket>("Websocket", ["sendStatefulRequest"]);
            statefulWebsocket.sendStatefulRequest.and.resolveTo(response);
            edge = DummyConfig.dummyEdge({ version: "2027.12.2" });
        });

        it("should send the request only once", async () => {
            await edge.subscribeScheduleWithState(statefulWebsocket, owner);
            await edge.subscribeScheduleWithState(statefulWebsocket, owner);

            expect(statefulWebsocket.sendStatefulRequest).toHaveBeenCalledTimes(1);
        });

        it("should send no further request while the first one is pending", async () => {
            await Promise.all([
                edge.subscribeScheduleWithState(statefulWebsocket, owner),
                edge.subscribeScheduleWithState(statefulWebsocket, owner),
            ]);

            expect(statefulWebsocket.sendStatefulRequest).toHaveBeenCalledTimes(1);
        });

        it("should retry after a failed request", async () => {
            spyOn(console, "warn");
            statefulWebsocket.sendStatefulRequest.and.rejectWith(new Error("Edge is not connected"));
            await edge.subscribeScheduleWithState(statefulWebsocket, owner);

            statefulWebsocket.sendStatefulRequest.and.resolveTo(response);
            await edge.subscribeScheduleWithState(statefulWebsocket, owner);
            await edge.subscribeScheduleWithState(statefulWebsocket, owner);

            expect(statefulWebsocket.sendStatefulRequest).toHaveBeenCalledTimes(2);
        });

        it("should resubscribe after reconnect when already subscribed and ignore when unsubscribed", async () => {
            await edge.resubscribeSchedule(statefulWebsocket);
            expect(statefulWebsocket.sendStatefulRequest).not.toHaveBeenCalled();

            await edge.subscribeScheduleWithState(statefulWebsocket, owner);
            expect(statefulWebsocket.sendStatefulRequest).toHaveBeenCalledTimes(1);

            await edge.resubscribeSchedule(statefulWebsocket);
            expect(statefulWebsocket.sendStatefulRequest).toHaveBeenCalledTimes(2);
        });
    });
});
