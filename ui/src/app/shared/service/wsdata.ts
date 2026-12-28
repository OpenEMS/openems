import { format } from "date-fns";
import { WebSocketSubject } from "rxjs/webSocket";
import { environment } from "src/environments";
import { JsonrpcMessage, JsonrpcNotification, JsonrpcRequest, JsonrpcResponse, JsonrpcResponseError, JsonrpcResponseSuccess, } from "../jsonrpc/base";
import { AuthenticateWithPasswordRequest } from "../jsonrpc/request/authenticateWithPasswordRequest";
import { EdgeRpcRequest } from "../jsonrpc/request/edgeRpcRequest";

export class WsData {
    // Holds Promises for JSON-RPC Requests. Id is a UUID.
    private requestPromises: Record<
        string,
        {
            resolve: (value: JsonrpcResponseSuccess) => void;
            reject: (reason?: unknown) => void;
        }
    > = {};

    /**
     * Sends a JSON-RPC request to a Websocket and registers a callback.
     *
     * @param ws
     * @param request
     */
    public sendRequest<T extends JsonrpcResponseSuccess = JsonrpcResponseSuccess>(
        ws: WebSocketSubject<JsonrpcMessage>,
        request: JsonrpcRequest,
    ): Promise<T> {
        if (environment.debugMode) {
            if (request instanceof EdgeRpcRequest) {
                console.info(
                    this.getLogPrefix() +
                        " Request      [" +
                        request.params.payload.method +
                        ":" +
                        request.params.edgeId +
                        "]",
                    request.params.payload.params,
                );
            } else if (request instanceof AuthenticateWithPasswordRequest) {
                console.info(this.getLogPrefix() + " Request      [" + AuthenticateWithPasswordRequest.METHOD + "]");
            } else {
                console.info(this.getLogPrefix() + " Request      [" + request.method + "]", request.params);
            }
        }

        const sanitizedRequest: Exclude<JsonrpcRequest, "requiredState"> = request;

        // create Promise
        const promise = new Promise<T>((resolve, reject) => {
            // check for existing Promise with this JSON-RPC Request ID
            if (sanitizedRequest.id in this.requestPromises) {
                reject("ID already exists"); // TODO JSONRPC_ID_NOT_UNIQUE(4000)
            } else {
                this.requestPromises[sanitizedRequest.id] = {
                    resolve: (value) => resolve(value as T),
                    reject,
                };
                ws.next(sanitizedRequest);
            }
        });

        promise.then(
            (response) => {
                if (environment.debugMode) {
                    if (sanitizedRequest instanceof EdgeRpcRequest) {
                        console.info(
                            this.getLogPrefix() +
                                " Response     [" +
                                sanitizedRequest.params.payload.method +
                                ":" +
                                sanitizedRequest.params.edgeId +
                                "]",
                            this.getEdgeRpcResult(response.result),
                        );
                    } else {
                        console.info(this.getLogPrefix() + " Response     [" + request.method + "]", response.result);
                    }
                }
            },
            () => {
                // Rejection is propagated to callers via the returned promise
            },
        );

        return promise;
    }

    /**
     * Sends a JSON-RPC notification to a Websocket.
     *
     * @param ws
     * @param notification
     */
    public sendNotification(ws: WebSocketSubject<JsonrpcMessage>, notification: JsonrpcNotification) {
        ws.next(notification);
    }

    /**
     * Handles a JSON-RPC response by resolving the previously registered request Promise.
     *
     * @param response
     */
    public handleJsonrpcResponse(response: JsonrpcResponse) {
        const promise = this.requestPromises[response.id];
        if (promise) {
            // this was a response on a request
            if (response instanceof JsonrpcResponseSuccess) {
                // Success Response -> resolve Promise
                promise.resolve(response);
            } else if (response instanceof JsonrpcResponseError) {
                // Named OpenEMS-Error Response -> reject Promise
                promise.reject(response);
            } else {
                // Undefined Error Response -> reject Promise
                // TODO use OpenemsError code
                promise.reject(
                    new JsonrpcResponseError(response.id, {
                        code: 0,
                        message: "Response is neither JsonrpcResponseSuccess nor JsonrpcResponseError: " + response,
                        data: {},
                    }),
                );
            }
        } else {
            // TODO throw exception
            console.warn("Got Response without Request", response);
        }
    }

    private getEdgeRpcResult(result: object): unknown {
        if (
            "payload" in result &&
            typeof result.payload === "object" &&
            result.payload !== null &&
            "result" in result.payload
        ) {
            return result.payload.result;
        }
        return result;
    }

    private getLogPrefix(): string {
        return environment.debugMode ? format(new Date(), "HH:mm:ss") : "";
    }
}
