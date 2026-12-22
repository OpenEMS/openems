import { FormlyFieldConfig } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { firstValueFrom, of } from "rxjs";
import { registerTranslateExtension, TranslateExtension } from "./translate.extension";

describe("TranslateExtension", () => {
    let translateSpy: jasmine.SpyObj<TranslateService>;

    beforeEach(() => {
        translateSpy = jasmine.createSpyObj<TranslateService>("TranslateService", ["stream"]);
        translateSpy.stream.and.returnValue(of("translated"));
    });

    it("prePopulate translates labels once when translate is enabled and label is present", () => {
        const extension = new TranslateExtension(translateSpy);
        const field: FormlyFieldConfig = {
            props: { translate: true, label: "GENERAL.OK" },
        };

        extension.prePopulate(field);
        expect(field.props?._translated).toBeTrue();
        expect(translateSpy.stream).toHaveBeenCalledOnceWith("GENERAL.OK");
        expect(field.expressions?.["props.label"]).toBeDefined();

        extension.prePopulate(field);
        expect(translateSpy.stream).toHaveBeenCalledTimes(1);
    });

    it("prePopulate ignores fields without translate flag or label", () => {
        const extension = new TranslateExtension(translateSpy);

        extension.prePopulate({ props: { label: "GENERAL.OK" } });
        extension.prePopulate({ props: { translate: true } });
        extension.prePopulate({});

        expect(translateSpy.stream).not.toHaveBeenCalled();
    });

    describe("registerTranslateExtension validation messages", () => {
        const getMessage = (name: string) => {
            const config = registerTranslateExtension(translateSpy);
            const entry = config.validationMessages.find((item) => item.name === name);
            if (!entry) {
                throw new Error(`Missing validation message: ${name}`);
            }
            return entry.message;
        };

        it("formats min message with decremented value when defined and empty string otherwise", async () => {
            const minMessage = getMessage("min");

            await firstValueFrom(minMessage(null, { props: { min: 5 } }));
            expect(translateSpy.stream).toHaveBeenCalledWith("FORMLY_FORM.VALIDATION.MIN", { min: 4 });

            await firstValueFrom(minMessage(null, { props: {} }));
            expect(translateSpy.stream).toHaveBeenCalledWith("FORMLY_FORM.VALIDATION.MIN", { min: "" });
        });

        it("formats max message with incremented value when defined and empty string otherwise", async () => {
            const maxMessage = getMessage("max");

            await firstValueFrom(maxMessage(null, { props: { max: 10 } }));
            expect(translateSpy.stream).toHaveBeenCalledWith("FORMLY_FORM.VALIDATION.MAX", { max: 11 });

            await firstValueFrom(maxMessage(null, {}));
            expect(translateSpy.stream).toHaveBeenCalledWith("FORMLY_FORM.VALIDATION.MAX", { max: "" });
        });
    });
});
