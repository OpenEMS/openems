import { ChangeDetectionStrategy, Component, forwardRef, input, signal } from "@angular/core";
import { ControlValueAccessor, FormsModule, NG_VALUE_ACCESSOR, ReactiveFormsModule } from "@angular/forms";
import { DatetimeChangeEventDetail } from "@ionic/core";
import { v4 as uuidv4 } from "uuid";
import { CommonUiModule } from "../../../../common-ui.module";

@Component({
    selector: "oe-schedule-task-timepicker-line",
    templateUrl: "./timepicker.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.OnPush,
    imports: [CommonUiModule, FormsModule, ReactiveFormsModule],
    providers: [
        { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => TaskFormTimePickerComponent), multi: true },
    ],
    styles: [
        `
            .datetime-button {
                &::part(native) {
                    background-color: var(--ion-color-toolbar-primary);
                }

                &::part(content) {
                    padding: 0 !important;
                }
            }

            .picker-opts {
                --background: none;
            }
        `,
    ],
})
export class TaskFormTimePickerComponent implements ControlValueAccessor {
    public readonly label = input<string>("");
    public readonly restrictTo15min = input<boolean>(false);

    private readonly value = signal<string | null>(null);
    private readonly elemId: string = `timepicker-${uuidv4()}`;
    private readonly disabled = signal<boolean>(false);

    private onChange: ((value: string | null) => void) | null = null;

    public writeValue(obj: string | null | undefined): void {
        this.value.set(obj ?? null);
    }

    public registerOnChange(fn: (value: string | null) => void): void {
        this.onChange = fn;
    }

    public registerOnTouched(_fn: () => void): void {
        // Not required
    }

    public setDisabledState(isDisabled: boolean): void {
        this.disabled.set(isDisabled);
    }

    private onValueChange(event: CustomEvent<DatetimeChangeEventDetail>): void {
        const rawValue = event.detail.value;
        const nextValue = typeof rawValue === "string" ? rawValue : this.getDefaultValue();
        this.value.set(nextValue);
        this.onChange?.(nextValue);
    }

    private getDefaultValue(): string {
        const date = new Date();

        if (this.restrictTo15min()) {
            const minutes = date.getMinutes();
            const snapped = Math.round(minutes / 15) * 15;
            date.setMinutes(snapped, 0, 0);
        }
        return date.toISOString();
    }
}
