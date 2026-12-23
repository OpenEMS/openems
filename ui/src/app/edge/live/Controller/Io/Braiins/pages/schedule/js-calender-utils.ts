import { Injector } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { OneTask } from "src/app/shared/jsonrpc/response/getOneTasksResponse";
import { ControllerBraiinsShared } from "../../shared/shared";

export class ControllerBraiinsManualPayload extends JsCalendar.OpenEMSPayload<{
    mode: ControllerBraiinsShared.Mode;
    class: string;
}> {
    public override toOneTasks<T extends { mode?: string | null }>(
        task: OneTask<T>,
        injector: Injector,
    ): string | null {
        const translateService = injector.get(TranslateService);
        return ControllerBraiinsShared.CONVERT_TO_MODE_LABEL(translateService)(task?.payload?.mode ?? null);
    }

    public toOpenEMSPayload(): {} {
        return {
            "openems.io:payload": this.value,
        };
    }

    public override update(task: JsCalendar.Task) {
        const taskPayload =
            "openems.io:payload" in task
                ? (task["openems.io:payload"] as {
                      mode: ControllerBraiinsShared.Mode;
                      class: string;
                  })
                : null;
        const value = taskPayload != null && "mode" in taskPayload ? taskPayload["mode"] : null;
        const clazz = taskPayload != null && "class" in taskPayload ? taskPayload["class"] : null;
        if (value != null && clazz != null) {
            this.setValue({ mode: value, class: clazz });
        }
    }

    public override toPayloadText(injector: Injector): string | null {
        const translateService = injector.get(TranslateService);
        return ControllerBraiinsShared.CONVERT_TO_MODE_LABEL(translateService)(this.value?.mode ?? null);
    }
}
