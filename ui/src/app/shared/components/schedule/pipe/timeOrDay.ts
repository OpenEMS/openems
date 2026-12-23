import { DatePipe } from "@angular/common";
import { Inject, LOCALE_ID, Pipe, PipeTransform } from "@angular/core";
import { parse } from "date-fns";
import { format } from "date-fns/format";
import { StringUtils } from "src/app/shared/utils/string/string.utils";
import { TimeUtils } from "src/app/shared/utils/time/timeutils";

@Pipe({
    name: "timeOrDate",
})
export class TimeOrDatePipe implements PipeTransform {
    private readonly datePipe: DatePipe;

    constructor(@Inject(LOCALE_ID) locale: string) {
        this.datePipe = new DatePipe(locale);
    }
    /**
     * Formats a time or date string for display (HH:mm or YYYY-MM-DD).
     *
     * This pipe handles ISO 8601 strings (extracts HH:mm) and plain HH:mm strings. If the input contains a date, it
     * will return the date in "YYYY-MM-DD" format. Defaults to "00:00" if the input is null, undefined, or an empty
     * string.
     *
     * @param value The time or date string (e.g., "2025-07-14T14:30:00.000Z" or "09:15").
     * @returns The formatted time string in "HH:mm" format, the date in "YYYY-MM-DD" format, or "00:00".
     */
    transform(value: string | null | undefined, timeFormat = "HH:mm"): string {
        if (value == null || value === "") {
            return "00:00";
        }
        StringUtils.assertIsString(value);
        if (TimeUtils.isTimeOnly(value)) {
            return format(parse(value, "HH:mm:ss", new Date()), timeFormat);
        }
        return this.datePipe.transform(value, timeFormat) ?? "00:00";
    }
}
