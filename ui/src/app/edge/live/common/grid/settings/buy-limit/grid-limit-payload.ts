import { Injector } from "@angular/core";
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
        injector: Injector,
    ): string | null {
        const translateService = injector.get(TranslateService);
        const payload = task?.payload;

        if (payload?.power == null) {
            return null;
        }

        return this.toLabel(payload.power, translateService);
    }

    public override toOpenEMSPayload(): {} {
        return {
            "openems.io:payload": this.value,
        };
    }

    public override update(task: JsCalendar.Task) {
        const taskPayload = "openems.io:payload" in task ? (task["openems.io:payload"] as { power: number }) : null;
        if (taskPayload?.power != null) {
            this.setValue({
                power: taskPayload.power,
                type: "SOFT",
            });
        }
    }

    public override toPayloadText(injector: Injector): string | null {
        const translateService = injector.get(TranslateService);
        if (this.value?.power == null) {
            return null;
        }

        return this.toLabel(this.value.power, translateService);
    }

    private toLabel(power: number, translate: TranslateService): string {
        return `${translate.instant("META.INDIVIDUAL_PERFORMANCE_LIMIT")}: ${Converter.POWER_IN_WATT(power)}`;
    }
}
