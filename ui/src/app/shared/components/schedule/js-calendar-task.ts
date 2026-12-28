import { Injector, Type } from "@angular/core";
import { TZDate } from "@date-fns/tz";
import { TranslateService } from "@ngx-translate/core";
import { add, isValid } from "date-fns";
import { ValidationResult } from "json-schema";
import * as Duration from "tinyduration";
import { JsonrpcRequest } from "src/app/shared/jsonrpc/base";
import { OneTask } from "../../jsonrpc/response/getOneTasksResponse";
import { EmptyObj, TIntRange } from "../../type/utility";
import { DateTimeUtils } from "../../utils/datetime/datetime-utils";
import { TimeUtils } from "../../utils/time/timeutils";

export namespace JsCalendar {
    export namespace Utils {
        function parseIsoDuration(isoDuration: string): Duration.Duration | null {
            try {
                const parsed = Duration.parse(isoDuration);
                return Object.keys(parsed).length > 0 ? parsed : null;
            } catch {
                return null;
            }
        }

        export function calculateEndTimeFromDuration(
            startDateString: string | null,
            isoDuration: string | null,
        ): string | null {
            if (startDateString == null || isoDuration == null) {
                return null;
            }
            const startDateTime = TimeUtils.isTimeOnly(startDateString)
                ? `1970-01-01T${startDateString}`
                : startDateString;
            const startDate = new TZDate(startDateTime, DateTimeUtils.getLocaleTimeZone());
            const duration = parseIsoDuration(isoDuration);
            if (!isValid(startDate) || duration == null) {
                return null;
            }

            return add(startDate, duration).toISOString();
        }

        export function computeIsoDuration(
            startDate: Date | null,
            endDate: Date | null,
        ): { duration: JsCalendar.Task["duration"] } | EmptyObj {
            if (startDate == null || endDate == null) {
                return {};
            }

            const MS_TO_MINUTE = 60 * 1000;
            const MS_TO_HOUR = MS_TO_MINUTE * 60;
            const MS_TO_DAY = MS_TO_HOUR * 24;

            let remainingMs = endDate.getTime() - startDate.getTime();

            const totalDays = Math.floor(remainingMs / MS_TO_DAY);
            remainingMs -= totalDays * MS_TO_DAY;

            const totalHours = Math.floor(remainingMs / MS_TO_HOUR);
            remainingMs -= totalHours * MS_TO_HOUR;

            const totalMinutes = Math.floor(remainingMs / MS_TO_MINUTE);
            remainingMs -= totalMinutes * MS_TO_MINUTE;

            const remainingSeconds = Math.floor(remainingMs / 1000);

            return {
                duration: Duration.serialize({
                    days: totalDays,
                    hours: totalHours,
                    minutes: totalMinutes,
                    seconds: remainingSeconds,
                }),
            };
        }

        export function formatIsoLocalDateTime(date: Date | null): string | null {
            if (date == null) {
                return null;
            }
            return `${date.getFullYear()}-${(date.getMonth() + 1).toString().padStart(2, "0")}-${date.getDate().toString().padStart(2, "0")}T${date.getHours().toString().padStart(2, "0")}:${date.getMinutes().toString().padStart(2, "0")}:00`;
        }

        /**
         * Parses the date string returned from an edge system and normalizes it to include the date part if missing.
         *
         * @param dateStr The date string returned from the edge system, which may be missing the date part if it is
         *   1970-01-01.
         * @returns A correct RFC 3339 date-time string with the date part included if it was missing.
         */
        export function normalizeDateString(dateStr: string): string {
            // Edge doesn't return the Date part if the date is 1970-01-01, so we need to add it back for the date parsing to work correctly
            const epochTimeFilter = /^\d{2}:\d{2}(:\d{2})?(\.\d{1,3})?$/;
            if (dateStr && epochTimeFilter.test(dateStr)) {
                return `1970-01-01T${dateStr}`;
            }

            return dateStr;
        }
    }

    export namespace WeekDays {
        export type WeekDayKey = "mo" | "tu" | "we" | "th" | "fr" | "sa" | "su";

        export interface WeekDayInfo {
            key: WeekDayKey;
            displayName: string;
        }

        export function getWeekDays(translate: TranslateService): WeekDayInfo[] {
            return [
                { key: "mo", displayName: translate.instant("GENERAL.WEEK.MONDAY") },
                { key: "tu", displayName: translate.instant("GENERAL.WEEK.TUESDAY") },
                { key: "we", displayName: translate.instant("GENERAL.WEEK.WEDNESDAY") },
                { key: "th", displayName: translate.instant("GENERAL.WEEK.THURSDAY") },
                { key: "fr", displayName: translate.instant("GENERAL.WEEK.FRIDAY") },
                { key: "sa", displayName: translate.instant("GENERAL.WEEK.SATURDAY") },
                { key: "su", displayName: translate.instant("GENERAL.WEEK.SUNDAY") },
            ];
        }
    }

    export class UpdateTaskRequest extends JsonrpcRequest {
        public static METHOD: string = "updateTask";
        public constructor(
            public override readonly params: {
                task: Task;
            },
        ) {
            super(UpdateTaskRequest.METHOD, params);
        }
    }

    export class AddTaskRequest extends JsonrpcRequest {
        public static METHOD: string = "addTask";
        public constructor(
            public override readonly params: {
                task: Task;
            },
        ) {
            super(AddTaskRequest.METHOD, params);
        }
    }

    export interface Task<Payload = {}> {
        "@type": "Task";
        start: string; // e.g. "08:30:00"
        /** JsCalendar format accepts multiple recurrenceRules per task */
        recurrenceRules: Types.RecurrenceRule[];

        uid?: string;
        updated?: string; // ISO timestamp string
        duration?: string; // e.g. "PT15M"

        /** Differentiates between controllers/components */
        ["openems.io:payload"]?: Payload;
    }

    export namespace Types {
        export type RecurrenceRule =
            | { frequency: "daily" }
            | {
                  frequency: "weekly";
                  byDay: JsCalendar.WeekDays.WeekDayKey[];
              }
            | {
                  frequency: "monthly";
                  byDay: { day: JsCalendar.WeekDays.WeekDayKey | null; nthOfPeriod: TIntRange<1, 5> | null }[];
              }
            | {
                  // TODO: to be implemented
                  frequency: "yearly";
              };

        export type UpdateTask<Payload extends Record<string, unknown> = {}> = Task<Payload> & {
            uid: string;
        };

        export type RuleOf<F extends string> = Extract<
            JsCalendar.Task["recurrenceRules"][number],
            { frequency: F } & object
        >;
    }

    export abstract class OpenEMSPayload<T = unknown> {
        public value: T | null = null;

        public get uiFormComponent(): Type<unknown> | null {
            return null;
        }

        public hasStartDate(): boolean {
            return true;
        }

        public setValue(value: typeof this.value) {
            this.value = value;
        }

        /**
         * Updates the task with new payload.
         *
         * @param task The task to update
         * @returns The updated payload.
         */
        public update(task: Task) {
            // Nothing
        }

        /**
         * Takes a payload and formats it to a payload text.
         *
         * @param injector The injector service
         * @returns A string representing the controller specific payload text.
         */
        public toPayloadText(injector: Injector): string | null {
            return null;
        }

        /**
         * Validates the value.
         *
         * @param translate The translate service
         * @returns A validation result
         */
        public validator(translate: TranslateService): ValidationResult {
            const isValid = this.value != null;
            if (isValid) {
                return { errors: [], valid: true };
            }

            return {
                errors: [
                    { message: translate.instant("JS_SCHEDULE.ADD_ERROR"), property: this?.value?.toString() ?? "" },
                ],
                valid: false,
            };
        }

        /** Formats a value to a OpenEMS payload. */
        public abstract toOpenEMSPayload(): { "openems.io:payload": Pick<Task<T>, "openems.io:payload"> } | EmptyObj;

        /**
         * Formats a one tasks payload to a display string.
         *
         * @param oneTask The one task to display
         * @param translate The translate service
         */
        public abstract toOneTasks<Payload extends Record<string, unknown> = {}>(
            oneTask: OneTask<Payload>,
            injector: Injector,
        ): string | null;
    }

    export class BaseOpenEMSPayload extends OpenEMSPayload<string | number | boolean | null> {
        public override value: string | number | boolean | null = null;

        public override toOneTasks(oneTask: OneTask, injector: Injector): string | null {
            return null;
        }
        public override validator(): ValidationResult {
            return { errors: [], valid: true };
        }
        public override toOpenEMSPayload(): {} {
            return {};
        }
    }

    export interface GetAllTasksResponse {
        jsonrpc: "2.0";
        id: string;
        result: {
            tasks: Task[];
        };
    }
}
