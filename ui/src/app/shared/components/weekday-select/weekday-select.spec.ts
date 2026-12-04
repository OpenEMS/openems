import { ComponentFixture, TestBed } from "@angular/core/testing";
import { WeekDayFormatter, WeekDayOption, WeekDaySelectComponent } from "./weekday-select";

describe("WeekDayFormatter", () => {
    const dayOptions: WeekDayOption[] = [
        { key: "mo", displayName: "Monday", shortName: "Mon" },
        { key: "tu", displayName: "Tuesday", shortName: "Tue" },
        { key: "we", displayName: "Wednesday", shortName: "Wed" },
        { key: "th", displayName: "Thursday", shortName: "Thu" },
        { key: "fr", displayName: "Friday", shortName: "Fri" },
        { key: "sa", displayName: "Saturday", shortName: "Sat" },
        { key: "su", displayName: "Sunday", shortName: "Sun" },
    ];

    it("formats consecutive ranges of 3+ days and pairs of 2 days", () => {
        const formatter = new WeekDayFormatter(dayOptions);

        expect(formatter.calculateDisplayTextForMultiple(["mo", "tu", "we", "fr", "sa"])).toBe("Mon - Wed, Fri, Sat");
    });

    it("deduplicates repeated keys and ignores unknown keys", () => {
        const formatter = new WeekDayFormatter(dayOptions);

        expect(formatter.calculateDisplayTextForMultiple(["mo", "mo", "tu", "we", "invalid"])).toBe("Mon - Wed");
    });
});

describe("WeekDaySelectComponent", () => {
    let fixture: ComponentFixture<WeekDaySelectComponent>;
    let component: WeekDaySelectComponent;

    const dayOptions: WeekDayOption[] = [
        { key: "mo", displayName: "Monday" },
        { key: "tu", displayName: "Tuesday" },
        { key: "we", displayName: "Wednesday" },
    ];

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [WeekDaySelectComponent],
        }).compileComponents();

        fixture = TestBed.createComponent(WeekDaySelectComponent);
        component = fixture.componentInstance;
        fixture.componentRef.setInput("dayOptions", dayOptions);
        fixture.componentRef.setInput("multiple", true);
    });

    it("updates selectedText when writeValue is called", () => {
        component.writeValue(["mo", "tu", "we"]);
        fixture.detectChanges();

        const ionSelect = fixture.nativeElement.querySelector("ion-select") as { selectedText?: string };
        expect(ionSelect.selectedText).toBe("Monday - Wednesday");
    });
});
