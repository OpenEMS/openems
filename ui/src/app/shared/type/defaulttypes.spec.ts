import { endOfMonth, endOfYear, startOfMonth, startOfYear, subDays } from "date-fns";

import { TestContext, TestingUtils } from "../components/shared/testing/utils.spec";
import { DefaultTypes, RGBColor, RGBValue } from "./defaulttypes";

describe("Defaulttypes", () => {
    describe("RGBColor", () => {
        it("#toString()", () => {
            const black = new RGBColor(0, 0, 0);
            expect(black.toString()).toEqual("rgb(0,0,0)");
        });

        it("#toString() - invalid values", () => {
            const allInvalid = new RGBColor(
                null as unknown as RGBValue,
                null as unknown as RGBValue,
                null as unknown as RGBValue,
            );
            expect(() => allInvalid.toString()).toThrow(Error("All values need to be valid"));
            const oneInvalid = new RGBColor(0, 0, null as unknown as RGBValue);
            expect(() => oneInvalid.toString()).toThrow(Error("All values need to be valid"));
        });

        it("#fromString() parses valid rgb and rgba strings", () => {
            expect(RGBColor.fromString("rgb(0, 0, 0)").toString()).toEqual("rgb(0,0,0)");
            expect(RGBColor.fromString("rgb(12, 34, 56)").toString()).toEqual("rgb(12,34,56)");
            expect(RGBColor.fromString("rgb(255, 255, 255)").toString()).toEqual("rgb(255,255,255)");
            expect(RGBColor.fromString("rgba(255, 128, 0, 0.5)").toString()).toEqual("rgb(255,128,0)");
        });

        it("#fromString() rejects invalid strings and out-of-range values", () => {
            expect(() => RGBColor.fromString(null)).toThrow(Error("Passed value is not of type string"));
            expect(() => RGBColor.fromString("invalid")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb()")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb(1, 2)")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb(a, b, c)")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb(12.9, 0, 0)")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb(12abc, 0, 0)")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb(, 0, 0)")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb( , 0, 0)")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb(1e2, 0, 0)")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb(256, 0, 0)")).toThrow(Error("All values need to be valid"));
            expect(() => RGBColor.fromString("rgb(-1, 0, 0)")).toThrow(Error("All values need to be valid"));
        });

        it("#toRgba() and #rgbStringToRgba()", () => {
            expect(new RGBColor(10, 20, 30).toRgba(0.4)).toEqual("rgba(10,20,30,0.4)");
            expect(() => new RGBColor(10, 20, 30).toRgba(null)).toThrow(Error("All values need to be valid"));
            expect(RGBColor.rgbStringToRgba(0.25, "rgb(1, 2, 3)")).toEqual("rgba(1,2,3,0.25)");
        });
    });

    describe("HistoryPeriod", () => {
        let testContext: TestContext;

        beforeEach(async () => {
            testContext = await TestingUtils.sharedSetup();
            testContext.translate.use("en");
        });

        it("#isWeekOrDay()", () => {
            const singleDay = new DefaultTypes.HistoryPeriod(new Date(2026, 0, 10), new Date(2026, 0, 10));
            const sevenDays = new DefaultTypes.HistoryPeriod(new Date(2026, 0, 1), new Date(2026, 0, 7));
            const eightDays = new DefaultTypes.HistoryPeriod(new Date(2026, 0, 1), new Date(2026, 0, 8));

            expect(singleDay.isWeekOrDay()).toBeTrue();
            expect(sevenDays.isWeekOrDay()).toBeTrue();
            expect(eightDays.isWeekOrDay()).toBeFalse();
        });

        it("#getText() formats total, today, yesterday, single day, month, year, and custom range", () => {
            const today = new Date();
            const yesterday = subDays(today, 1);

            testContext.service.periodString = DefaultTypes.PeriodString.TOTAL;
            expect(
                new DefaultTypes.HistoryPeriod(today, today).getText(testContext.translate, testContext.service),
            ).toBe("Total");

            testContext.service.periodString = DefaultTypes.PeriodString.DAY;
            expect(
                new DefaultTypes.HistoryPeriod(today, today).getText(testContext.translate, testContext.service),
            ).toContain("Today");
            expect(
                new DefaultTypes.HistoryPeriod(yesterday, yesterday).getText(
                    testContext.translate,
                    testContext.service,
                ),
            ).toContain("Yesterday");

            const singleHistoricDay = new Date(2024, 4, 15);
            expect(
                new DefaultTypes.HistoryPeriod(singleHistoricDay, singleHistoricDay).getText(
                    testContext.translate,
                    testContext.service,
                ),
            ).toBe("Wednesday, 2024-05-15");

            const mayMonth = new Date(2024, 4, 1);
            expect(
                new DefaultTypes.HistoryPeriod(startOfMonth(mayMonth), endOfMonth(mayMonth)).getText(
                    testContext.translate,
                    testContext.service,
                ),
            ).toBe("May 2024");

            expect(
                new DefaultTypes.HistoryPeriod(startOfYear(mayMonth), endOfYear(mayMonth)).getText(
                    testContext.translate,
                    testContext.service,
                ),
            ).toBe("2024");

            expect(
                new DefaultTypes.HistoryPeriod(new Date(2024, 4, 1), new Date(2024, 4, 5)).getText(
                    testContext.translate,
                    testContext.service,
                ),
            ).toBe("from 2024-05-01 to 2024-05-05");
        });
    });
});
