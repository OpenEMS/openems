import { FormlyExtension, FormlyFieldConfig } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";

export class TranslateExtension implements FormlyExtension {
    constructor(private translate: TranslateService) {}
    prePopulate(field: FormlyFieldConfig) {
        const props = field.props || {};
        if (!props.translate || props._translated || !props.label) {
            return;
        }

        props._translated = true;
        field.expressions = {
            ...(field.expressions || {}),
            "props.label": this.translate.stream(props.label),
        };
    }
}

export function registerTranslateExtension(translate: TranslateService) {
    return {
        validationMessages: [
            {
                name: "required",
                message() {
                    return translate.stream("FORMLY_FORM.VALIDATION.MANDATORY_FIELD");
                },
            },
            {
                name: "min",
                message(_err: unknown, field: FormlyFieldConfig) {
                    const min = field.props?.min;
                    return translate.stream("FORMLY_FORM.VALIDATION.MIN", {
                        min: min !== undefined ? min - 1 : undefined,
                    });
                },
            },
            {
                name: "email",
                message(_err: unknown, field: FormlyFieldConfig) {
                    return translate.stream("FORMLY_FORM.VALIDATION.EMAIL", { email: field.formControl?.value });
                },
            },
            {
                name: "zip",
                message() {
                    return translate.stream("FORMLY_FORM.VALIDATION.INVALID_ZIPCODE");
                },
            },
            {
                name: "max",
                message(_err: unknown, field: FormlyFieldConfig) {
                    const max = field.props?.max;
                    return translate.stream("FORMLY_FORM.VALIDATION.MAX", {
                        max: max !== undefined ? max + 1 : undefined,
                    });
                },
            },
        ],
        extensions: [
            {
                name: "translate",
                extension: new TranslateExtension(translate),
            },
        ],
    };
}
