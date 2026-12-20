import { ComponentFixture, TestBed } from "@angular/core/testing";
import { FormControl, FormGroup } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";

import { TimeLineComponent } from "./picktime.component";

describe("Picktime", () => {
    let fixture: ComponentFixture<TimeLineComponent>;
    let component: TimeLineComponent;
    let formGroup: FormGroup;

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [TimeLineComponent],
            providers: [provideTranslateService()],
        }).compileComponents();

        fixture = TestBed.createComponent(TimeLineComponent);
        component = fixture.componentInstance;

        formGroup = new FormGroup({
            startTime: new FormControl("08:00"),
        });

        fixture.componentRef.setInput("formGroup", formGroup);
        fixture.componentRef.setInput("controlName", "startTime");
    });

    it("#onTimeChange - should update form control value", () => {
        component["onTimeChange"]("12:30");

        expect(formGroup.get("startTime")?.value).toBe("12:30");
    });

    it("#onTimeChange - should mark form control as dirty", () => {
        const control = formGroup.get("startTime");

        expect(control?.dirty).toBe(false);

        component["onTimeChange"]("12:30");

        expect(control?.dirty).toBe(true);
    });

    it("#onTimeChange - should ignore null", () => {
        const control = formGroup.get("startTime");

        component["onTimeChange"](null);

        expect(control?.value).toBe("08:00");
        expect(control?.dirty).toBe(false);
    });

    it("#onTimeChange - should not throw if control does not exist", () => {
        fixture.componentRef.setInput("controlName", "unknownControl");

        expect(() => component["onTimeChange"]("12:30")).not.toThrow();
    });
});
