import { ChangeDetectionStrategy, Component, computed, forwardRef, input, signal } from "@angular/core";
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from "@angular/forms";
import { SelectCustomEvent } from "@ionic/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";

@Component({
    selector: "oe-weekday-select",
    templateUrl: "./weekday-select.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.OnPush,
    imports: [CommonUiModule],
    providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => WeekDaySelectComponent), multi: true }],
})
export class WeekDaySelectComponent implements ControlValueAccessor {
    public readonly dayOptions = input<WeekDayOption[]>([]);
    public readonly multiple = input<boolean>(false);
    public readonly placeholder = input<string>("");

    private readonly value = signal<string | string[] | null>(null);
    private readonly disabled = signal<boolean>(false);
    private touched = false;

    private onChange: ((value: string[] | string | null) => void) | null = null;
    private onTouched: (() => void) | null = null;

    private readonly displayText = computed<string>(() => {
        const currentValue = this.value();
        if (currentValue == null) {
            return "";
        }

        const formatter = new WeekDayFormatter(this.dayOptions());
        if (this.multiple()) {
            return Array.isArray(currentValue) ? formatter.calculateDisplayTextForMultiple(currentValue) : "";
        }
        return typeof currentValue === "string" ? formatter.calculateDisplayTextForSingle(currentValue) : "";
    });

    public writeValue(obj: string | string[] | null | undefined): void {
        this.value.set(obj ?? null);
    }

    public registerOnChange(fn: (value: string[] | string | null) => void): void {
        this.onChange = fn;
    }

    public registerOnTouched(fn: () => void): void {
        this.onTouched = fn;
    }

    public setDisabledState(disabled: boolean): void {
        this.disabled.set(disabled);
    }

    private markAsTouched(): void {
        if (!this.touched) {
            this.onTouched?.();
            this.touched = true;
        }
    }

    private onValueChange(event: SelectCustomEvent<string | string[]>): void {
        const newValue = event.detail.value ?? null;
        this.value.set(newValue);
        this.markAsTouched();
        this.onChange?.(newValue);
    }
}

export interface WeekDayOption {
    key: string;
    displayName: string;
    shortName?: string;
}

export class WeekDayFormatter {
    constructor(private readonly dayOptions: WeekDayOption[]) {}

    public calculateDisplayTextForSingle(selectedKey: string): string {
        const day = this.dayOptions.find((day) => day.key === selectedKey);
        return day ? this.getDayName(day) : "";
    }

    public calculateDisplayTextForMultiple(selectedKeys: string[]): string {
        const selectedIndexes = Array.from(
            new Set(selectedKeys.map((key) => this.dayOptions.findIndex((day) => day.key === key))),
        )
            .filter((index) => index !== -1)
            .sort((a, b) => a - b);
        const parts: string[] = [];

        let oneAfterAnotherDayIndexes: number[] = [];
        let previousDayIndex = -1;
        for (const idx of selectedIndexes) {
            if (previousDayIndex === -1 || idx === previousDayIndex + 1) {
                oneAfterAnotherDayIndexes.push(idx);
            } else {
                if (oneAfterAnotherDayIndexes.length !== 0) {
                    parts.push(this.formatOneAfterAnotherDays(oneAfterAnotherDayIndexes));
                }
                oneAfterAnotherDayIndexes = [idx];
            }

            previousDayIndex = idx;
        }

        if (oneAfterAnotherDayIndexes.length !== 0) {
            parts.push(this.formatOneAfterAnotherDays(oneAfterAnotherDayIndexes));
        }

        return parts.join(", ");
    }

    private formatOneAfterAnotherDays(daysIdx: number[]): string {
        const days = daysIdx.map((idx) => this.dayOptions[idx]);
        if (days.length === 0) {
            return "";
        } else if (days.length === 1) {
            return this.getDayName(days[0]);
        } else if (days.length === 2) {
            return this.getDayName(days[0]) + ", " + this.getDayName(days[1]);
        } else {
            return this.getDayName(days[0]) + " - " + this.getDayName(days.at(-1)!);
        }
    }

    private getDayName(day: WeekDayOption): string {
        return day.shortName ?? day.displayName;
    }
}
