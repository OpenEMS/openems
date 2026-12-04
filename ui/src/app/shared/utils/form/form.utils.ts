import { AbstractControl, FormArray, FormControl, FormGroup, ValidationErrors, ValidatorFn, Validators, } from "@angular/forms";
import { FormlyFieldConfig } from "@ngx-formly/core";

// @ts-strict-ignore TS2510 - Base constructors must all have the same return type
export class OeFormControl<T = unknown> extends FormControl<T> {
    private ignore = false;

    setIgnore(value: boolean): this {
        this.ignore = value;
        return this;
    }

    getIgnore(): boolean {
        return this.ignore;
    }
}

/** Helper functions for interacting with angular forms and formGroups */
export namespace FormUtils {
    export function isIgnoredFormControl(control: AbstractControl): boolean {
        return control instanceof OeFormControl && control["ignore"];
    }

    export function hasDirtyNonIgnoredControls(control: AbstractControl): boolean {
        if (control instanceof FormGroup || control instanceof FormArray) {
            return Object.values(control.controls).some((child) => hasDirtyNonIgnoredControls(child));
        }

        return control.dirty && !isIgnoredFormControl(control);
    }

    /**
     * Searches for a formControl in a given formGroup
     *
     * @param f The formGroup
     * @param formControlName The control to search for
     * @returns The formControl if found, else null
     */
    export function findFormControlSafely<T extends AbstractControl>(
        f: FormGroup | null,
        formControlName: string,
    ): AbstractControl | null {
        if (f == null) {
            return null;
        }

        const controls = f.controls;

        if (formControlName in controls) {
            return controls[formControlName] as T;
        }

        for (const el of Object.values(controls)) {
            if (el instanceof FormGroup) {
                const result = findFormControlSafely<T>(el, formControlName);
                if (result != null) {
                    return result;
                }
            } else if (el instanceof FormControl && el.value instanceof FormGroup) {
                const result = findFormControlSafely<T>(el.value, formControlName);
                if (result != null) {
                    return result;
                }
            }
        }

        return null;
    }

    /**
     * Finds a formControls in a given formGroup and returns the value
     *
     * @template T The expected type of the control's value.
     * @param f The formGroup
     * @param formControlName The formControl to search for
     * @returns The <T>control if found, else null
     */
    export function findFormControlsValueSafely<T>(f: FormGroup, formControlName: string): T | null {
        const formControl: AbstractControl | null = FormUtils.findFormControlSafely(f, formControlName);

        if (!formControl) {
            return null;
        }

        return formControl.value as T;
    }

    /**
     * Filters fields with a specific props key
     *
     * @param fields The fields
     * @param key The key to look for
     * @returns Fields if key in {@link FormlyFieldConfig.props formlyfield props}, else empty arr
     */
    export function filterFieldPropsWithKey(fields: FormlyFieldConfig[], key: string): FormlyFieldConfig[] {
        return fields.filter((field) => {
            return field?.props != null && key in field.props;
        });
    }

    export namespace Validations {
        /**
         * Creates a required validator whose error object carries a translatable message under `message`, e.g. readable
         * via `control.errors["required"].message`
         *
         * @param errorMessage The translation key used as error message
         * @returns The validator function
         */
        export function requiredValidatorFn(errorMessage: string): ValidatorFn {
            return (control: AbstractControl): ValidationErrors | null => {
                const error = Validators.required(control);
                return error == null ? null : { required: { message: errorMessage } };
            };
        }

        /**
         * Creates a min validator whose error object carries a translatable message under `message`, e.g. readable via
         * `control.errors["min"].message`
         *
         * @param min The minimum allowed value
         * @param errorMessage The translation key used as error message
         * @returns The validator function
         */
        export function minValidatorFn(min: number, errorMessage: string): ValidatorFn {
            return (control: AbstractControl): ValidationErrors | null => {
                const error = Validators.min(min)(control);
                return error == null ? null : { min: { ...error["min"], message: errorMessage } };
            };
        }
    }
}
