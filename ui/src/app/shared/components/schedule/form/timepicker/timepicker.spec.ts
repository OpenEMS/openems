import { ComponentFixture, TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { TaskFormTimePickerComponent } from "./timepicker";

describe("TaskFormTimePickerComponent", () => {
    let fixture: ComponentFixture<TaskFormTimePickerComponent>;
    let component: TaskFormTimePickerComponent;

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [TaskFormTimePickerComponent],
            providers: [provideTranslateService()],
        }).compileComponents();

        fixture = TestBed.createComponent(TaskFormTimePickerComponent);
        component = fixture.componentInstance;
    });

    it("does not invoke onChange when writeValue is called", () => {
        const onChangeSpy = jasmine.createSpy("onChange");
        component.registerOnChange(onChangeSpy);

        component.writeValue("1970-01-01T08:00:00");

        expect(onChangeSpy).not.toHaveBeenCalled();
    });

    it("propagates disabled state to ion-datetime-button", () => {
        component.setDisabledState(true);
        fixture.detectChanges();

        const button = fixture.nativeElement.querySelector("ion-datetime-button") as { disabled?: boolean };
        expect(button.disabled).toBeTrue();
    });
});
