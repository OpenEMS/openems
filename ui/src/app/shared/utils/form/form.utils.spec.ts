import { FormBuilder, FormControl, FormGroup } from "@angular/forms";
import { FormUtils, OeFormControl } from "./form.utils";

describe("FormUtils", () => {
    it("#hasDirtyNonIgnoredControls - ignores dirty controls marked with ignore", () => {
        const ignoredControl = new OeFormControl(false);
        ignoredControl.setIgnore(true);
        ignoredControl.setValue(true);
        ignoredControl.markAsDirty();
        const formGroup = new FormGroup({ ignoredControl });

        expect(FormUtils.hasDirtyNonIgnoredControls(formGroup)).toBeFalse();
    });

    it("#hasDirtyNonIgnoredControls - detects dirty controls not marked with ignore", () => {
        const ignoredControl = new OeFormControl(false);
        ignoredControl.setIgnore(true);
        ignoredControl.setValue(true);
        ignoredControl.markAsDirty();
        const includedControl = new FormControl("");
        includedControl.setValue("changed");
        includedControl.markAsDirty();
        const formGroup = new FormGroup({ ignoredControl, includedControl });

        expect(FormUtils.hasDirtyNonIgnoredControls(formGroup)).toBeTrue();
    });

    it("#findFormControlSafely - control not found", () => {
        const formGroup: FormGroup = new FormGroup({});
        expect(FormUtils.findFormControlSafely(formGroup, "control")).toEqual(null);
    });

    it("#findFormControlSafely - control found", () => {
        const formGroup: FormGroup = new FormGroup({
            control: new FormControl(),
        });
        expect(FormUtils.findFormControlSafely(formGroup, "control")).toEqual(formGroup.controls["control"]);
    });

    it("#findFormControlSafely - control nested deeper found", () => {
        const formGroup: FormGroup = new FormGroup({
            some: new FormBuilder().group({
                some: new FormBuilder().group({
                    something: new FormControl(),
                    control: new FormControl(1000),
                }),
            }),
        });
        expect(FormUtils.findFormControlSafely(formGroup, "control")).toEqual(
            ((formGroup.controls["some"] as FormGroup).controls["some"] as FormGroup).controls["control"],
        );
    });

    it("#findFormControlsValueSafely - control nested deeper found", () => {
        const formGroup: FormGroup = new FormGroup({
            some: new FormBuilder().group({
                some: new FormBuilder().group({
                    something: new FormControl(),
                    control: new FormControl(1000),
                }),
            }),
        });
        expect(FormUtils.findFormControlsValueSafely<number>(formGroup, "control")).toEqual(1000);
    });

    it("#findFormControlsValueSafely - control nested deeper not found", () => {
        const formGroup: FormGroup = new FormGroup({
            some: new FormBuilder().group({
                some: new FormBuilder().group({
                    something: new FormControl(),
                    control2: new FormControl(1000),
                }),
            }),
        });
        expect(FormUtils.findFormControlsValueSafely<number>(formGroup, "control")).toEqual(null);
    });
});
