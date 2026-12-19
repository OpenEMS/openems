import type { GetSchedule } from "../../components/edge/config-components/energy/getSchedule";
import { JsonrpcNotification, JsonrpcRequest } from "../base";

/**
 * The current optimization status and schedule. A Backend connection wraps this notification in an edgeRpc envelope.
 *
 * ```json
 * { "jsonrpc": "2.0", "method": "schedule", "params": { "status": "INACTIVE", "data": [] } }
 * ```
 */
export class ScheduleNotification extends JsonrpcNotification {
    public static readonly METHOD: string = "schedule";

    public constructor(
        public override readonly params: {
            status: "INACTIVE" | "REOPTIMIZING_CURRENT" | "OPTIMIZING_FUTURE" | "OPTIMIZED";
            startedAt?: string;
            reason?: string;
            data: GetSchedule.Response["result"]["data"];
        },
    ) {
        super(ScheduleNotification.METHOD, params);
    }
}

export class SubscribeScheduleNotification extends JsonrpcRequest {
    public static readonly METHOD: string = "subscribeSchedule";

    public constructor(
        public override readonly params: {
            subscribe: boolean;
        },
    ) {
        super(SubscribeScheduleNotification.METHOD, params);
    }
}
