import { Injector } from "@angular/core";
import { Edge } from "src/app/shared/components/edge/edge";
import { Role } from "src/app/shared/type/role";
import { JsCalendar } from "./js-calendar-task";
import OpenEMSPayload = JsCalendar.OpenEMSPayload;

export type PayloadInfoKey = string;
export interface PayloadInfo {
    key: PayloadInfoKey;
    displayText: string;
    description?: string;
}

export abstract class PayloadFactory {
    public decodePayloadFromTask(task: JsCalendar.Task): JsCalendar.OpenEMSPayload<unknown> | null {
        const payloadData = task["openems.io:payload"] as { class: string };
        if (!payloadData?.class) {
            return null;
        }

        const payload = this.createPayload(payloadData.class);
        payload.update(task);
        return payload;
    }

    /**
     * Checks if user can add or update tasks.
     *
     * @param edge The edge
     * @returns True if user can edit a task
     */
    public canWrite(edge: Edge | null): boolean {
        return edge?.roleIsAtLeast(Role.OWNER) ?? false;
    }

    public abstract getPayloadInfos(injector: Injector): PayloadInfo[];

    public abstract createPayload(key: PayloadInfoKey): JsCalendar.OpenEMSPayload<unknown>;

    public abstract createDefaultPayload(): JsCalendar.OpenEMSPayload<unknown>;

    public abstract getPayloadKey(payload: JsCalendar.OpenEMSPayload<unknown>): PayloadInfoKey | null;
}

export type PayloadCreationFunc = () => JsCalendar.OpenEMSPayload<unknown>;

export class SinglePayloadFactory extends PayloadFactory {
    constructor(
        private readonly payloadCreationFunc: PayloadCreationFunc,
        private readonly payloadKey: string,
    ) {
        super();
    }

    public override decodePayloadFromTask(task: JsCalendar.Task): JsCalendar.OpenEMSPayload<unknown> | null {
        const payloadData = task["openems.io:payload"];
        if (!payloadData) {
            return null;
        }

        const payload = this.createPayload(this.payloadKey);
        payload.update(task);
        return payload;
    }

    public override getPayloadInfos(_injector: Injector): PayloadInfo[] {
        return [{ key: this.payloadKey, displayText: "" }];
    }

    public override createDefaultPayload(): OpenEMSPayload<unknown> {
        return this.payloadCreationFunc();
    }

    public override createPayload(key: PayloadInfoKey): JsCalendar.OpenEMSPayload<unknown> {
        if (key !== this.payloadKey) {
            throw new Error(`Unsupported payload key: ${key}. Only ${this.payloadKey} is supported.`);
        }
        return this.payloadCreationFunc();
    }

    public override getPayloadKey(_payload: JsCalendar.OpenEMSPayload<unknown>): PayloadInfoKey | null {
        return this.payloadKey;
    }
}
