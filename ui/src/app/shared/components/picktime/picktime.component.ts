import { ChangeDetectionStrategy, Component, input } from "@angular/core";
import { FormGroup, FormsModule, ReactiveFormsModule } from "@angular/forms";
import { IonicModule } from "@ionic/angular";
import { v4 as uuidv4 } from "uuid";
import { CommonUiModule } from "../../common-ui.module";
import { FormUtils } from "../../utils/form/form.utils";

@Component({
    selector: "oe-time-line",
    standalone: true,
    templateUrl: "./picktime.component.html",
    imports: [FormsModule, ReactiveFormsModule, CommonUiModule, IonicModule],
    changeDetection: ChangeDetectionStrategy.OnPush,
    styles: [
        `
            .datetime-button {
                justify-content: flex-end;

                &::part(native) {
                    background-color: var(--ion-color-toolbar-primary);
                }

                &::part(content) {
                    padding: 0 !important;
                }
            }

            .picker-opts {
                --background: transparent;
                --wheel-highlight-background: transparent;
            }

            .button-grid {
                width: max-content;
                margin: 0 auto;
                background: transparent;
            }
        `,
    ],
})
export class TimeLineComponent {
    public readonly formGroup = input.required<FormGroup>();

    public readonly controlName = input.required<string>();

    public readonly name = input<string>("");

    public readonly lineStyle = input<{ name?: Partial<CSSStyleDeclaration> }>();

    public readonly minuteValues = input<string>();

    private readonly spinnerId: string = uuidv4();

    private get controlValue(): string | null {
        const value = FormUtils.findFormControlSafely(this.formGroup(), this.controlName())?.value;
        return typeof value === "string" ? value : null;
    }

    private onTimeChange(value: string | string[] | null | undefined): void {
        if (typeof value !== "string") {
            return;
        }

        const control = FormUtils.findFormControlSafely(this.formGroup(), this.controlName());
        if (control == null) {
            return;
        }
        control.setValue(value);
        control.markAsDirty();
    }
}
