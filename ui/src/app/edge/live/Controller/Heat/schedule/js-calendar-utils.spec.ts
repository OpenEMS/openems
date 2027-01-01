import { Injector } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import heatEn from "../i18n/en.json";
import { PropertyMode } from "../shared/shared";
import { HeatManualPayload } from "./js-calendar-utils";

describe("HeatManualPayload", () => {
    let translate: TranslateService;
    let injector: Injector;

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            providers: [provideTranslateService()],
        }).compileComponents();

        translate = TestBed.inject(TranslateService);
        translate.setTranslation("en", heatEn, true);
        translate.use("en");

        injector = TestBed.inject(Injector);
    });

    it("serializes the OpenEMS payload", () => {
        const payload = new HeatManualPayload();
        payload.setValue({ mode: PropertyMode.SURPLUS });

        expect(payload.toOpenEMSPayload()).toEqual({
            "openems.io:payload": { mode: PropertyMode.SURPLUS },
        });
    });

    it("restores the mode from an incoming task", () => {
        const payload = new HeatManualPayload();

        payload.update({
            "@type": "Task",
            start: "2026-04-22T08:00:00",
            recurrenceRules: [],
            "openems.io:payload": {
                mode: PropertyMode.FAST_HEAT,
            },
        });

        expect(payload["value"]).toEqual({ mode: PropertyMode.FAST_HEAT });
    });

    it("formats the payload text with localized mode labels", () => {
        const payload = new HeatManualPayload();
        payload.update({
            "@type": "Task",
            start: "2026-04-22T08:00:00",
            recurrenceRules: [],
            "openems.io:payload": {
                mode: PropertyMode.OFF,
            },
        });

        const text = payload.toPayloadText(injector);
        expect(text).toBe("No heating");
    });
});
