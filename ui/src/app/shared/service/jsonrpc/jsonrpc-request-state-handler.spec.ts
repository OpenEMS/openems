import { Injector, signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { ActivatedRoute, convertToParamMap, Router } from "@angular/router";
import { ModalController } from "@ionic/angular";
import { of } from "rxjs";
import { JsonrpcRequest } from "../../jsonrpc/base";
import { EdgeRpcRequest } from "../../jsonrpc/request/edgeRpcRequest";
import { Edge } from "../../shared";
import { States } from "../../states/states";
import { AuthService } from "../auth/auth.service";
import { Pagination } from "../pagination";
import { RouteService } from "../route/route.service";
import { Service } from "../service";
import { UserService } from "../user.service";
import { Websocket } from "../websocket";
import { JsonrpcRequestStateHandler } from "./jsonrpc-request-state-handler";

describe("JsonrpcRequestStateHandler rejection handling", () => {
    let handler: JsonrpcRequestStateHandler;
    let pagination: Pagination;
    let websocket: Websocket;
    let request: EdgeRpcRequest;
    const state = signal(States.EDGE_SELECTED);
    const currentEdge = signal<Edge | null>(null);
    const authenticate = jasmine.createSpy("authenticate");
    const reconnectIfNeeded = jasmine.createSpy("reconnectIfNeeded");
    const sendStatelessRequest = jasmine.createSpy("sendStatelessRequest");
    const navigate = jasmine.createSpy("navigate");
    const updateCurrentEdge = jasmine.createSpy("updateCurrentEdge");

    beforeEach(() => {
        state.set(States.EDGE_SELECTED);
        currentEdge.set(null);
        authenticate.and.resolveTo();
        reconnectIfNeeded.and.resolveTo();
        sendStatelessRequest.calls.reset();
        navigate.calls.reset();
        navigate.and.resolveTo(true);
        updateCurrentEdge.calls.reset();
        updateCurrentEdge.and.resolveTo(null);
        handler = new JsonrpcRequestStateHandler();
        const websocketMock = {
            state,
            reconnectIfNeeded,
            sendStatelessRequest: sendStatelessRequest,
            jsonRpcRequestHandler: handler,
            injector: null as Injector | null,
        };
        TestBed.configureTestingModule({
            providers: [
                Pagination,
                { provide: Websocket, useValue: websocketMock },
                { provide: AuthService, useValue: { authenticate } },
                { provide: Service, useValue: { currentEdge, updateCurrentEdge } },
                { provide: Router, useValue: { navigate } },
                {
                    provide: ActivatedRoute,
                    useValue: {
                        paramMap: of(convertToParamMap({ edgeId: "edge0" })),
                        snapshot: { paramMap: convertToParamMap({ edgeId: "edge0" }) },
                    },
                },
                { provide: RouteService, useValue: { getRouteParam: () => "edge0" } },
                { provide: ModalController, useValue: {} },
                { provide: UserService, useValue: {} },
            ],
        });
        websocketMock.injector = TestBed.inject(Injector);
        websocket = TestBed.inject(Websocket);
        pagination = TestBed.inject(Pagination);
        const payload = new JsonrpcRequest("test", {});
        spyOnProperty(payload, "RequiredState").and.returnValue(States.EDGE_SUBSCRIBED);
        request = new EdgeRpcRequest({ edgeId: "edge0", payload });
    });

    it("rejects a missing edge with an Error", async () => {
        await expectAsync(pagination.subscribeEdge(null, websocket)).toBeRejectedWithError(
            "Cannot subscribe to an edge: no edge selected.",
        );
        expect(state()).toBe(States.EDGE_SELECTED);
    });

    it("propagates a missing-edge rejection from state establishment", async () => {
        await expectAsync(handler.establishRequestMinState(request, websocket)).toBeRejectedWithError(
            "Cannot subscribe to an edge: no edge selected.",
        );
    });

    it("rejects a stateful request without sending it when state establishment fails", async () => {
        await expectAsync(Websocket.prototype.sendStatefulRequest.call(websocket, request)).toBeRejectedWithError(
            "Cannot subscribe to an edge: no edge selected.",
        );
        expect(sendStatelessRequest).not.toHaveBeenCalled();
    });

    it("propagates a reconnect rejection", async () => {
        const error = new Error("Connection failed");
        state.set(States.WEBSOCKET_CONNECTION_CLOSED);
        reconnectIfNeeded.and.rejectWith(error);
        await expectAsync(handler.establishRequestMinState(request, websocket)).toBeRejectedWith(error);
    });

    it("propagates an authentication rejection", async () => {
        const error = new Error("Authentication failed");
        authenticate.and.rejectWith(error);
        await expectAsync(handler.establishRequestMinState(request, websocket)).toBeRejectedWith(error);
    });

    it("propagates an edge lookup rejection", async () => {
        const error = new Error("Edge lookup failed");
        spyOn(pagination, "getEdge").and.rejectWith(error);
        await expectAsync(handler.establishRequestMinState(request, websocket)).toBeRejectedWith(error);
    });

    it("resolves without subscribing when the required state is already established", async () => {
        state.set(States.EDGE_SUBSCRIBED);
        const subscribeEdge = spyOn(pagination, "subscribeEdge");
        await expectAsync(handler.establishRequestMinState(request, websocket)).toBeResolved();
        expect(subscribeEdge).not.toHaveBeenCalled();
    });

    it("resubscribes the edge schedule when re-subscribing the edge after a websocket reconnect", async () => {
        const resubscribeSchedule = jasmine.createSpy("resubscribeSchedule").and.resolveTo();
        const subscribeChannelsOnReconnect = jasmine.createSpy("subscribeChannelsOnReconnect");
        const edge = { id: "edge0", resubscribeSchedule, subscribeChannelsOnReconnect } as unknown as Edge;
        currentEdge.set(edge);
        updateCurrentEdge.and.resolveTo(edge);
        (websocket as unknown as { sendStatefulRequest: jasmine.Spy }).sendStatefulRequest = jasmine
            .createSpy("sendStatefulRequest")
            .and.resolveTo({});
        (TestBed.inject(Service) as unknown as { websocket: Websocket }).websocket = websocket;
        state.set(States.WEBSOCKET_CONNECTION_CLOSED);
        reconnectIfNeeded.calls.reset();

        await expectAsync(handler.establishRequestMinState(request, websocket)).toBeResolved();
        expect(reconnectIfNeeded).toHaveBeenCalledOnceWith();
        expect(state()).toBe(States.EDGE_SUBSCRIBED);
        expect(subscribeChannelsOnReconnect).toHaveBeenCalledOnceWith(websocket);
        expect(resubscribeSchedule).toHaveBeenCalledOnceWith(websocket);
    });

    it("subscribes to a new edge and resubscribes its channels when switching edges", async () => {
        const edge0 = {
            id: "edge0",
            resubscribeSchedule: jasmine.createSpy("resubscribeSchedule0").and.resolveTo(),
            subscribeChannelsOnReconnect: jasmine.createSpy("subscribeChannelsOnReconnect0"),
        } as unknown as Edge;
        const edge1 = {
            id: "edge1",
            resubscribeSchedule: jasmine.createSpy("resubscribeSchedule1").and.resolveTo(),
            subscribeChannelsOnReconnect: jasmine.createSpy("subscribeChannelsOnReconnect1"),
        } as unknown as Edge;
        const sendStatefulRequest = jasmine.createSpy("sendStatefulRequest").and.resolveTo({});
        (websocket as unknown as { sendStatefulRequest: jasmine.Spy }).sendStatefulRequest = sendStatefulRequest;
        (TestBed.inject(Service) as unknown as { websocket: Websocket }).websocket = websocket;

        await pagination.subscribeEdge(edge0, websocket);
        expect(state()).toBe(States.EDGE_SUBSCRIBED);
        expect(sendStatefulRequest).toHaveBeenCalledTimes(1);

        // Switching to a different edge must send SubscribeEdgesRequest even though state is already EDGE_SUBSCRIBED
        await pagination.subscribeEdge(edge1, websocket);
        expect(sendStatefulRequest).toHaveBeenCalledTimes(2);
        expect(edge1.subscribeChannelsOnReconnect).toHaveBeenCalledOnceWith(websocket);
        expect(edge1.resubscribeSchedule).toHaveBeenCalledOnceWith(websocket);
    });

    it("fetches the requested edge in getEdge when currentEdge is a different edge", async () => {
        const edge0 = { id: "edge0" } as unknown as Edge;
        const edge1 = { id: "edge1" } as unknown as Edge;
        currentEdge.set(edge0);
        updateCurrentEdge.and.resolveTo(edge1);
        state.set(States.EDGE_SUBSCRIBED);

        const resolved = await pagination.getEdge("edge1", websocket);
        expect(updateCurrentEdge).toHaveBeenCalledOnceWith("edge1");
        expect(resolved).toBe(edge1);
    });
});
