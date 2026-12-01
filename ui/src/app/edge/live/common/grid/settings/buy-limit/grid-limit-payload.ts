import { TranslateService } from "@ngx-translate/core";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { Converter } from "src/app/shared/components/shared/converter";
import { OneTask } from "src/app/shared/jsonrpc/response/getOneTasksResponse";

export enum GridLimitDirection {
    IMPORT = "IMPORT",
    EXPORT = "EXPORT",
}

export class GridLimitPayload extends JsCalendar.OpenEMSPayload<{
    power: number;
    type: "SOFT" | "SOFT_FALLBACK" | "HARD";
}> {
    public override toOneTasks<T extends { power?: number | null }>(
        task: OneTask<T>,
        translate: TranslateService,
    ): string | null {
        const payload = task?.payload;

        if (payload?.power == null) {
            return null;
        }

        return this.toLabel(payload.power, translate);
    }

    public override toOpenEMSPayload(): {} {
        return {
            "openems.io:payload": this.value,
        };
    }

    public override update(
        payload: JsCalendar.OpenEMSPayload<{ power: number; type: "SOFT" | "SOFT_FALLBACK" | "HARD" }>,
        task: JsCalendar.Task<ReturnType<typeof this.toOpenEMSPayload>>,
    ) {
        const taskPayload = "openems.io:payload" in task ? (task["openems.io:payload"] as { power: number }) : null;

        if (taskPayload?.power != null) {
            payload.setValue({
                power: taskPayload.power,
                type: "SOFT",
            });
        }

        return payload;
    }

    public override toPayloadText<T extends { power?: number | null }>(
        translate: TranslateService,
    ): JsCalendar.Types.TaskParser<T> {
        return (value: JsCalendar.Task<T>) => {
            const payload = value?.["openems.io:payload"];

            if (payload?.power == null) {
                return null;
            }

            return this.toLabel(payload.power, translate);
        };
    }

    private toLabel(power: number, translate: TranslateService): string {
        return `${translate.instant("META.INDIVIDUAL_PERFORMANCE_LIMIT")}: ${Converter.POWER_IN_WATT(power)}`;
    }
}
