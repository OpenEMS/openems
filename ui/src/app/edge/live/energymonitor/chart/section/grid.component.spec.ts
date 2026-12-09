import { registerLocaleData } from "@angular/common";
import localeDe from "@angular/common/locales/de";
import localeDeExtra from "@angular/common/locales/extra/de";
import { ActivatedRoute, Router } from "@angular/router";
import { TranslateService } from "@ngx-translate/core";
import { Subject } from "rxjs";
import { DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { NavigationService } from "src/app/shared/components/navigation/service/navigation.service";
import { UnitvaluePipe } from "src/app/shared/pipe/unitvalue/unitvalue.pipe";
import { Service, GridMode } from "src/app/shared/shared";
import { DefaultTypes } from "src/app/shared/type/defaulttypes";
import { SvgImagePosition, SvgSquare, SvgSquarePosition, SvgTextPosition } from "./abstractsection.component";
import { AnimationService } from "./animation.service";
import { GridSectionComponent } from "./grid.component";

function makeMockSummary(gridBuyPrice: number | null, buyActivePower = 0): DefaultTypes.Summary {
    return {
        grid: {
            powerRatio: 0,
            activePowerL1: 0,
            activePowerL2: 0,
            activePowerL3: 0,
            buyActivePower,
            maxBuyActivePower: 0,
            sellActivePower: 0,
            sellActivePowerL1: 0,
            sellActivePowerL2: 0,
            sellActivePowerL3: 0,
            maxSellActivePower: 0,
            gridMode: GridMode.ON_GRID,
            restrictionMode: 0,
            gridBuyPrice: gridBuyPrice!,
        },
        system: { totalPower: 0, autarchy: 0, selfConsumption: 0, state: 0 },
        storage: {},
        production: {},
        consumption: {},
    } as DefaultTypes.Summary;
}

function makeComponent(): GridSectionComponent {
    const meta = DummyConfig.Component.META();
    meta.properties["currency"] = "EUR";
    const config = DummyConfig.from(meta);
    const translate = jasmine.createSpyObj<TranslateService>("TranslateService", ["instant"]);
    translate.instant.and.callFake((key: string) => key);
    const service = jasmine.createSpyObj<Service>("Service", ["getConfig"]);
    service.getConfig.and.resolveTo(config);
    const unitpipe = jasmine.createSpyObj<UnitvaluePipe>("UnitvaluePipe", ["transform"]);
    unitpipe.transform.and.returnValue("0 kW");
    const component = new GridSectionComponent(
        translate,
        service,
        jasmine.createSpyObj<NavigationService>("NavigationService", ["position"]),
        jasmine.createSpyObj<Router>("Router", ["navigate"]),
        jasmine.createSpyObj<ActivatedRoute>("ActivatedRoute", ["toString"]),
        unitpipe,
        jasmine.createSpyObj<AnimationService>("AnimationService", [], { toggleAnimation$: new Subject<boolean>() }),
    );

    // Simulate the square state that updateOnWindowResize would set up.
    component["square"] = new SvgSquare(84, new SvgTextPosition(42, 48, 30), new SvgImagePosition("", 16, 52, 48));
    component["squarePosition"] = new SvgSquarePosition(-115, -42);
    component["innerRadius"] = 120;
    component["isEnabled"] = true;

    return component;
}

describe("GridSectionComponent – grid buy price text offset", () => {
    beforeAll(() => registerLocaleData(localeDe, "de", localeDeExtra));

    it("shifts the power label by the responsive price line spacing when price first appears", async () => {
        const component = makeComponent();
        const originalY = component["square"].valueText.y as number;

        await component._updateCurrentData(makeMockSummary(0.05));

        expect(component["gridBuyPrice"]!.valueTextYPosition).toBeCloseTo(
            originalY - (3 + component["gridBuyPrice"]!.fontsize * 1.1),
        );
        expect(component["gridBuyPrice"]!.yPosition).toBeCloseTo(originalY);
        expect(component["square"].valueText.y).toBe(originalY);
    });

    it("positions the price above the icon without changing the square baseline", async () => {
        const component = makeComponent();
        const iconY = component["square"].image.y as number;

        await component._updateCurrentData(makeMockSummary(0.05));

        const priceY = component["gridBuyPrice"]?.yPosition as number;
        expect(priceY).toBeLessThan(iconY);
    });

    it("does not shift again on subsequent calls when price stays", async () => {
        const component = makeComponent();
        await component._updateCurrentData(makeMockSummary(0.05));
        const yAfterFirst = component["gridBuyPrice"]!.valueTextYPosition;

        await component._updateCurrentData(makeMockSummary(0.05));

        expect(component["gridBuyPrice"]!.valueTextYPosition).toBeCloseTo(yAfterFirst);
    });

    it("calculates price properties only once per update, including price changes and resizes", async () => {
        const component = makeComponent();
        const layout = component as unknown as {
            calculateSubValueProperties: (typeof component)["calculateSubValueProperties"];
        };
        const calculate = spyOn(layout, "calculateSubValueProperties").and.callThrough();

        for (const price of [0.05, 0.05, 0, -0.05, null, null, 0.05]) {
            calculate.calls.reset();
            await component._updateCurrentData(makeMockSummary(price));
            expect(calculate).toHaveBeenCalledTimes(1);
        }

        component.updateOnWindowResize(140, 120, 240, 240);
        calculate.calls.reset();
        await component._updateCurrentData(makeMockSummary(0.05));
        expect(calculate).toHaveBeenCalledTimes(1);
    });

    it("restores original y when price disappears", async () => {
        const component = makeComponent();
        const originalY = component["square"].valueText.y as number;

        await component._updateCurrentData(makeMockSummary(0.05));
        await component._updateCurrentData(makeMockSummary(null));

        expect(component["square"].valueText.y).toBe(originalY);
        expect(component["gridBuyPrice"]).toBeNull();
    });

    for (const radius of [40, 120, 400]) {
        it(`recalculates the offset after a real resize to radius ${radius}`, async () => {
            const component = makeComponent();
            await component._updateCurrentData(makeMockSummary(0.05));

            component.updateOnWindowResize(radius + 20, radius, radius * 2, radius * 2);
            const unshiftedY = component["square"].valueText.y;
            const iconY = component["square"].image.y;
            const fontsize = Math.max(11, component["square"].valueText.fontsize * 0.7);
            // Resize must update both labels immediately, without waiting for another data tick.
            expect(component["gridBuyPrice"]!.fontsize).toBe(fontsize);
            expect(component["gridBuyPrice"]!.valueTextYPosition).toBeCloseTo(unshiftedY - (3 + fontsize * 1.1));
            expect(component["gridBuyPrice"]!.yPosition).toBeCloseTo(unshiftedY);
            await component._updateCurrentData(makeMockSummary(0.05));

            expect(component["gridBuyPrice"]!.valueTextYPosition).toBeCloseTo(unshiftedY - (3 + fontsize * 1.1));
            expect(component["square"].valueText.y).toBe(unshiftedY);
            expect(component["gridBuyPrice"]!.yPosition).toBeCloseTo(unshiftedY);
            expect(component["gridBuyPrice"]!.yPosition).toBeLessThan(iconY);
            expect(component["square"].image.y).toBe(iconY);
            await component._updateCurrentData(makeMockSummary(null));
            expect(component["square"].valueText.y).toBe(unshiftedY);
        });
    }

    for (const price of [0, -0.05]) {
        it(`keeps the responsive price line for a price of ${price}`, async () => {
            const component = makeComponent();
            const originalY = component["square"].valueText.y;
            await component._updateCurrentData(makeMockSummary(price));
            expect(component["gridBuyPrice"]).not.toBeNull();
            expect(component["gridBuyPrice"]!.yPosition).toBeCloseTo(originalY);
            expect(component["gridBuyPrice"]!.valueTextYPosition).toBeLessThan(originalY);
            expect(component["square"].valueText.y).toBe(originalY);
        });
    }

    it("restores the same positions across repeated appearance and disappearance", async () => {
        const component = makeComponent();
        const originalY = component["square"].valueText.y;
        for (let index = 0; index < 3; index++) {
            await component._updateCurrentData(makeMockSummary(0.05));
            expect(component["gridBuyPrice"]!.yPosition).toBeCloseTo(originalY);
            await component._updateCurrentData(makeMockSummary(null));
            expect(component["square"].valueText.y).toBe(originalY);
        }
    });

    it("adds the requested icon padding on resize", () => {
        const component = makeComponent();
        const originalY = component["square"].image.y;
        component["setElementHeight"]();
        expect(component["square"].image.y).toBeCloseTo(originalY * 0.7 + 4);
    });

    it("ignores position updates when no square is available", () => {
        const component = makeComponent();
        Object.assign(component, { square: null });
        expect(() => component["updateGridBuyPricePositions"]()).not.toThrow();
    });

    it("does not shift texts when no price is available", async () => {
        const component = makeComponent();
        const originalY = component["square"].valueText.y as number;

        await component._updateCurrentData(makeMockSummary(null));

        expect(component["square"].valueText.y).toBe(originalY);
    });
});
