import { ChangeDetectionStrategy, Component, computed, Input, signal } from "@angular/core";
import { ValidationErrors } from "@angular/forms";
import { IonInput } from "@ionic/angular";
import { takeUntil } from "rxjs/operators";
import { Converter } from "../../shared/converter";
import { AbstractModalLine } from "../abstract-modal-line";
import { ButtonLabel } from "../modal-button/modal-button";

@Component({
    selector: "oe-modal-line",
    templateUrl: "./modal-line.html",
    styles: [
        `
            .toggle-name {
                font-weight: 600;
                font-size: medium;
            }
        `,
    ],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false,
})
export class ModalLineComponent extends AbstractModalLine {
    // Width of Left Column, Right Column is (100% - leftColumn)
    @Input({ required: true }) protected leftColumnWidth!: number;
    @Input({ required: true }) protected hideValue: boolean = false;

    @Input() protected button: ButtonLabel | null = null;
    /** ControlName for interactive Button */
    @Input({ required: true }) protected control!:
        | { type: "TOGGLE" }
        | { type: "INPUT"; properties?: { unit: "W"; type: IonInput["type"] } }
        /* the available select options*/
        | { type: "SELECT"; options: { value: string; name: string }[] }
        | { type: "TEXT"; valueConverter?: Converter }
        | { type: "BUTTON"; button: ButtonLabel };

    /** Fixed indentation of the modal-line */
    @Input() protected textIndent: TextIndentation = TextIndentation.NONE;

    /** Error text for the ion-input, taken from the first validation error's `message` (a translation key) */
    protected readonly inputErrorText = computed(() => {
        const errors = this.controlErrors();
        const firstError: unknown = errors != null ? Object.values(errors)[0] : null;
        const message = (firstError as { message?: string } | null)?.message;
        return this.translate.instant(message ?? "GENERAL.INPUT_NOT_VALID");
    });

    /** Validation errors of the bound control, kept in a signal so the error text updates on status changes */
    private readonly controlErrors = signal<ValidationErrors | null>(null);

    override ngOnInit() {
        super.ngOnInit();
        const control = this.formGroup?.get(this.controlName);
        if (control == null) {
            return;
        }
        this.controlErrors.set(control.errors);
        control.statusChanges
            .pipe(takeUntil(this.stopOnDestroy))
            .subscribe(() => this.controlErrors.set(control.errors));
        control.valueChanges
            .pipe(takeUntil(this.stopOnDestroy))
            .subscribe(() => this.controlErrors.set(control.errors));
    }

    /** Toggle */
    protected toggleOnEnter(event: KeyboardEvent, controlName: string) {
        const control = this.formGroup.get(controlName);
        if (control != null && control.disabled === false) {
            control.setValue(!control.value);
            event.preventDefault();
        }
    }

    /** Select */
    protected selectOnEnter(event: KeyboardEvent, controlName: string) {
        const control = this.formGroup.get(controlName);
        if (control) {
            control.setValue(!control.value);
            event.preventDefault();
        }
    }
}

export enum TextIndentation {
    NONE = "0%",
    SINGLE = "5%",
    DOUBLE = "10%",
}
