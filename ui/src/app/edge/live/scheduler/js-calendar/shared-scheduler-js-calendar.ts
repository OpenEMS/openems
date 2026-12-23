import { Injector } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { ValidationResult } from "json-schema";
import { NavigationTree } from "src/app/shared/components/navigation/shared";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { OneTask } from "src/app/shared/jsonrpc/response/getOneTasksResponse";
import { EdgeConfig, Service } from "src/app/shared/shared";
import { WidgetFactory } from "src/app/shared/type/widget";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { StringUtils } from "src/app/shared/utils/string/string.utils";

export namespace SharedSchedulerJsCalendar {
    export function getNavigationTree(
        translate: TranslateService,
        component: EdgeConfig.Component,
    ): ConstructorParameters<typeof NavigationTree> {
        return new NavigationTree(
            component.id + "/scheduler-js-calendar",
            { baseString: component.id + "/scheduler-js-calendar" },
            { name: "battery-full-outline", color: "medium" },
            "Serieller Multi Use",
            "label",
            [
                new NavigationTree(
                    "schedule",
                    { baseString: "schedule" },
                    { name: "calendar-outline", color: "warning" },
                    translate.instant("EDGE.INDEX.WIDGETS.EVSE.SCHEDULE.SCHEDULE"),
                    "label",
                    [
                        new NavigationTree(
                            "edit-task",
                            { baseString: "edit-task" },
                            { name: "create-outline" },
                            translate.instant("JS_SCHEDULE.EDIT_TASK"),
                            "label",
                            [],
                            null,
                            { showOrder: "HIDE" },
                        ),
                        new NavigationTree(
                            "add-task",
                            { baseString: "add-task" },
                            { name: "add-outline" },
                            translate.instant("JS_SCHEDULE.ADD_TASK"),
                            "label",
                            [],
                            null,
                            { showOrder: "HIDE" },
                        ),
                    ],
                    null,
                ),
            ],
            null,
        ).toConstructorParams();
    }

    /**
     * Gets the controller options.
     *
     * @param service The service
     * @returns A list of available values with labels
     */
    export function getControllerOptions(service: Service): { value: string; label: string }[] {
        const edge = service.currentEdge();
        const config = edge.getConfigSignal()();
        if (config == null) {
            return [];
        }
        const factories =
            Object.values(config.factories ?? {})
                ?.flat()
                ?.filter((el) => el.componentIds?.length > 0) ?? [];
        const controllerOptions: { value: string; label: string }[] = [];

        for (const factory of factories) {
            switch (factory.id) {
                case WidgetFactory[WidgetFactory["Controller.Symmetric.Balancing"]]:
                case WidgetFactory[WidgetFactory["Controller.Asymmetric.PeakShaving"]]:
                case WidgetFactory[WidgetFactory["Controller.Symmetric.PeakShaving"]]:
                case WidgetFactory[WidgetFactory["Controller.TimeslotPeakshaving"]]:
                case WidgetFactory[WidgetFactory["Controller.Ess.FixActivePower"]]: {
                    for (const componentId of factory.componentIds) {
                        const component = config.getComponentSafely(componentId);
                        if (component == null) {
                            continue;
                        }
                        controllerOptions.push({
                            value: component.id,
                            label: component.alias,
                        });
                    }
                    break;
                }
                default:
                    break;
            }
        }

        return controllerOptions;
    }

    export class SchedulerJsCalendarPayload extends JsCalendar.OpenEMSPayload<{
        controllerIds: string[];
    }> {
        public override update(task: JsCalendar.Task) {
            const taskPayload = task["openems.io:payload"] as { controllerIds: string[] };
            const value = taskPayload && "controllerIds" in taskPayload ? taskPayload["controllerIds"] : null;
            if (value != null) {
                this.setValue({ controllerIds: value });
            }
        }

        public override toOneTasks<Payload extends { controllerIds?: string[] }>(
            oneTask: OneTask<Payload>,
            injector: Injector,
        ): string | null {
            AssertionUtils.assertIsDefined(injector);
            const service = injector.get(Service);
            const edge = service.currentEdge();
            const config = edge.getConfigSignal()();
            if (config == null) {
                return null;
            }
            return (
                oneTask.payload.controllerIds
                    ?.map((controllerId) => {
                        return config.getComponentSafelyOrDefault(controllerId).alias;
                    })
                    ?.join(",") ?? null
            );
        }

        public override toOpenEMSPayload(): {} {
            return { "openems.io:payload": this.value };
        }

        public override toPayloadText(injector: Injector): string | null {
            AssertionUtils.assertIsDefined(injector);
            const service = injector.get(Service);
            if (this.value == null) {
                return null;
            }

            const controllerOptions = SharedSchedulerJsCalendar.getControllerOptions(service);
            return controllerOptions
                .filter((el) => StringUtils.isInArr(el.value, this.value?.controllerIds ?? null))
                .map((el) => el.label)
                .join(",");
        }

        public override validator(translate: TranslateService): ValidationResult {
            const isValid = this.value != null;
            if (isValid) {
                return { errors: [], valid: true };
            }

            return {
                errors: [
                    {
                        message: translate.instant("JS_SCHEDULE.ADD_ERROR"),
                        property: this.value?.controllerIds?.toString() ?? "",
                    },
                ],
                valid: false,
            };
        }
    }
}
