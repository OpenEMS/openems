import { WebSocketSubject } from "rxjs/webSocket";
import { environment } from "src/environments";
import { JsonrpcMessage, JsonrpcNotification, JsonrpcRequest, JsonrpcResponse, JsonrpcResponseError, JsonrpcResponseSuccess, } from "../jsonrpc/base";
import { EdgeRpcRequest } from "../jsonrpc/request/edgeRpcRequest";
import { WsData } from "./wsdata";

class UnknownJsonrpcResponse extends JsonrpcResponse {
    public constructor(id: string) {
        super(id);
    }
}

describe("WsData", () => {
    let wsData: WsData = new WsData();
    let wsSpy: jasmine.SpyObj<WebSocketSubject<JsonrpcMessage>> = jasmine.createSpyObj<
        WebSocketSubject<JsonrpcMessage>
    >("WebSocketSubject", ["next"]);
    const originalDebugMode: boolean = environment.debugMode;

    beforeEach(() => {
        wsData = new WsData();
        wsSpy = jasmine.createSpyObj<WebSocketSubject<JsonrpcMessage>>("WebSocketSubject", ["next"]);
        environment.debugMode = false;
    });

    afterEach(() => {
        environment.debugMode = originalDebugMode;
    });

    it("should send a request and resolve when a matching success response arrives", async () => {
        const request = new JsonrpcRequest("testMethod", { key: "value" }, "req-1");
        const promise = wsData.sendRequest(wsSpy, request);

        expect(wsSpy.next).toHaveBeenCalledOnceWith(request);

        const response = new JsonrpcResponseSuccess("req-1", { ok: true });
        wsData.handleJsonrpcResponse(response);

        await expectAsync(promise).toBeResolvedTo(response);
    });

    it("should reject when a matching error response arrives", async () => {
        const request = new JsonrpcRequest("testMethod", {}, "req-err");
        const promise = wsData.sendRequest(wsSpy, request);

        const errorResponse = new JsonrpcResponseError("req-err", {
            code: 500,
            message: "Internal error",
            data: {},
        });
        wsData.handleJsonrpcResponse(errorResponse);

        await expectAsync(promise).toBeRejectedWith(errorResponse);
    });

    it("should reject with a fallback JsonrpcResponseError for unknown response types", async () => {
        const request = new JsonrpcRequest("testMethod", {}, "req-unknown");
        const promise = wsData.sendRequest(wsSpy, request);

        wsData.handleJsonrpcResponse(new UnknownJsonrpcResponse("req-unknown"));

        await expectAsync(promise).toBeRejectedWith(jasmine.any(JsonrpcResponseError));
    });

    it("should reject without sending when a request with a duplicate id is sent", async () => {
        const firstRequest = new JsonrpcRequest("testMethod", {}, "dup-id");
        const duplicateRequest = new JsonrpcRequest("testMethod", {}, "dup-id");

        const firstPromise = wsData.sendRequest(wsSpy, firstRequest);
        const duplicatePromise = wsData.sendRequest(wsSpy, duplicateRequest);

        expect(wsSpy.next).toHaveBeenCalledTimes(1);
        await expectAsync(duplicatePromise).toBeRejectedWith("ID already exists");

        wsData.handleJsonrpcResponse(new JsonrpcResponseSuccess("dup-id", {}));
        await expectAsync(firstPromise).toBeResolved();
    });

    it("should log nested EdgeRpc payload result safely when debugMode is enabled", async () => {
        environment.debugMode = true;
        const infoSpy = spyOn(console, "info");
        const innerRequest = new JsonrpcRequest("getEdgeConfig", {}, "inner-1");
        const edgeRequest = new EdgeRpcRequest({ edgeId: "edge0", payload: innerRequest });

        const promise = wsData.sendRequest(wsSpy, edgeRequest);
        const response = new JsonrpcResponseSuccess(edgeRequest.id, {
            payload: { result: { components: {} } },
        });
        wsData.handleJsonrpcResponse(response);

        await expectAsync(promise).toBeResolvedTo(response);
        expect(infoSpy).toHaveBeenCalledWith(jasmine.stringContaining("Response     [getEdgeConfig:edge0]"), {
            components: {},
        });
    });

    it("should forward notifications to the websocket", () => {
        const notification = new JsonrpcNotification("currentData", { value: 42 });

        wsData.sendNotification(wsSpy, notification);

        expect(wsSpy.next).toHaveBeenCalledOnceWith(notification);
    });

    it("should warn when receiving a response with no matching pending request", () => {
        const warnSpy = spyOn(console, "warn");
        const response = new JsonrpcResponseSuccess("missing-id", {});

        wsData.handleJsonrpcResponse(response);

        expect(warnSpy).toHaveBeenCalledOnceWith("Got Response without Request", response);
    });
});
