import { Injector, reflectComponentType } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { EnergyScheduler } from "src/app/shared/components/edge/config-components/energy/energy";
import { DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { OneTasksComponent } from "src/app/shared/components/schedule/one-tasks/one-tasks";
import { PayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { TestContext, TestingUtils } from "src/app/shared/components/shared/testing/utils.spec";
import { OneTask } from "src/app/shared/jsonrpc/response/getOneTasksResponse";
import { CommonGridHomeComponent } from "./new-navigation";

describe("CommonGridHomeComponent", () => {
    let testContext: TestContext;

    beforeEach(async () => {
        testContext = await TestingUtils.sharedSetup();
    });

    it("provides valid inputs and a payload factory for upcoming grid-limit tasks", async () => {
        const edge = DummyConfig.dummyEdge({});
        const config = DummyConfig.convertDummyEdgeConfigToRealEdgeConfig(
            DummyConfig.from(DummyConfig.Component.META()),
        );
        const injector = TestBed.inject(Injector);
        const view = await CommonGridHomeComponent.getFormlyGeneralView(
            edge,
            config,
            new EnergyScheduler(config),
            injector,
        );
        const oneTasks = view.lines.find(
            (line) => line.type === "component-line" && line.component === OneTasksComponent,
        );
        if (oneTasks?.type !== "component-line") {
            throw new Error("Missing upcoming tasks component.");
        }

        const inputs = oneTasks.inputs ?? {};
        expect(Object.keys(inputs)).toEqual(["componentId", "payloadFactory"]);
        expect(inputs["componentId"]).toBe("_meta");
        const declaredInputs = reflectComponentType(OneTasksComponent)?.inputs.map((input) => input.templateName);
        for (const inputName of Object.keys(inputs)) {
            expect(declaredInputs).toContain(inputName);
        }

        const payloadFactory: unknown = inputs["payloadFactory"];
        if (!(payloadFactory instanceof PayloadFactory)) {
            throw new Error("Missing upcoming tasks payload factory.");
        }

        const task: OneTask<{ power: number }> = {
            uid: "grid-limit",
            start: "2026-12-07T12:00:00Z",
            end: "2026-12-07T13:00:00Z",
            duration: "PT1H",
            payload: { power: 1000 },
        };
        const expectedLabel = `${testContext.translate.instant("META.INDIVIDUAL_PERFORMANCE_LIMIT")}: 1.000 W`;
        expect(payloadFactory.createDefaultPayload().toOneTasks(task, injector)).toBe(expectedLabel);
        expect(payloadFactory.createPayload("Manual").toOneTasks(task, injector)).toBe(expectedLabel);
    });
});
