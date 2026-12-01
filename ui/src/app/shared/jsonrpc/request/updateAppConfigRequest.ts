import { JsonrpcRequest } from "../base";

/**
 * Represents a JSON-RPC Request to update the configuration of an OpenEMS Edge App.
 *
 * ```json
 * {
 *   "jsonrpc": "2.0",
 *   "id": UUID,
 *   "method": "updateAppConfig",
 *   "params": {
 *     "componentId": string,
 *     "properties": { "<name>": unknown }
 *   }
 * }
 * ```
 */
export class UpdateAppConfigRequest extends JsonrpcRequest {
    private static METHOD: string = "updateAppConfig";

    public constructor(
        public override readonly params: {
            componentId: string;
            properties: { [key: string]: any };
        },
    ) {
        super(UpdateAppConfigRequest.METHOD, params);
    }
}
