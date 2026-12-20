import { signal } from "@angular/core";
import { FormGroup } from "@angular/forms";
import { Component as DummyComponent, DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { TestContext, TestingUtils } from "src/app/shared/components/shared/testing/utils.spec";
import { JsonrpcResponseSuccess } from "src/app/shared/jsonrpc/base";
import { Edge, EdgeConfig } from "src/app/shared/shared";
import { Role } from "src/app/shared/type/role";
import de from "../../shared/i18n/de.json";
import { ChargeModeComponent, Mode } from "./chargemode";

function success(): JsonrpcResponseSuccess {
    return new JsonrpcResponseSuccess("id", {});
}

class ChargeModeHarness extends ChargeModeComponent {
    private testComponent: EdgeConfig.Component | null = null;
    private testEdge: Edge | null = null;

    public static create(component: EdgeConfig.Component, edge: Edge): ChargeModeHarness {
        const instance = Object.create(ChargeModeHarness.prototype) as ChargeModeHarness;
        instance.testComponent = component;
        instance.testEdge = edge;
        Object.defineProperty(instance, "form", { value: signal(new FormGroup({})) });
        instance.form.set(instance.getFormGroup());
        return instance;
    }

    public getForm(): FormGroup {
        return this.form();
    }

    public refreshForm(): void {
        this.form.set(this.getFormGroup());
    }

    public async save(context: TestContext): Promise<void> {
        Object.defineProperty(this, "translate", { value: context.translate });
        await this.applyChanges(
            this.form(),
            context.service,
            context.service.websocket,
            this.getComponent(),
            this.getEdge(),
        );
    }

    protected override getComponent(): EdgeConfig.Component {
        return this.testComponent!;
    }

    protected override getEdge(): Edge {
        return this.testEdge!;
    }
}

describe("EVSE storage priority", () => {
    let context: TestContext;
    let edge: Edge;
    let component: EdgeConfig.Component;

    function cluster(id: string, ids: string[], priority: unknown, enabled = true): DummyComponent {
        return {
            id,
            alias: id,
            factory: { id: "Evse.Controller.Cluster", natureIds: [] },
            properties: {
                enabled,
                "ctrl.ids": ids,
                ...(priority === undefined ? {} : { surplusEssHasPriority: priority }),
            },
        };
    }

    function configure(...clusters: DummyComponent[]): void {
        const config = DummyConfig.from(DummyConfig.Component.EVSE_CONTROLLER_SINGLE("single0"), ...clusters);
        component = config.getComponent("single0");
        spyOn(edge, "getCurrentConfig").and.returnValue(config);
    }

    function view() {
        return ChargeModeComponent.generateView(context.translate, component, edge);
    }

    beforeEach(async () => {
        context = await TestingUtils.sharedSetup();
        context.translate.setTranslation("de", de, true);
        edge = DummyConfig.dummyEdge({ role: Role.OWNER });
    });

    for (const [priority, expected] of [
        [true, true],
        [false, false],
        ["true", true],
        ["false", false],
    ] as const) {
        it(`offers and initializes the priority value ${priority}`, () => {
            configure(cluster("cluster0", ["single0"], priority));
            const toggle = view().lines.find((line) => line.type === "toggle-line");
            expect(toggle?.controlName).toBe("surplusEssHasPriority");
            expect(toggle?.hide).toBeUndefined();
            expect(ChargeModeHarness.create(component, edge).getForm().value.surplusEssHasPriority).toBe(expected);
        });
    }

    for (const priority of [undefined, null, "invalid"]) {
        it(`hides unsupported property ${String(priority)}`, () => {
            const fixture = cluster("cluster0", ["single0"], priority);
            if (priority === undefined) {
                expect(Object.hasOwn(fixture.properties, "surplusEssHasPriority")).toBeFalse();
            }
            configure(fixture);
            expect(view().lines.some((line) => line.type === "toggle-line")).toBeFalse();
            expect(ChargeModeHarness.create(component, edge).getForm().contains("surplusEssHasPriority")).toBeFalse();
        });
    }

    it("refreshes a string default as a Boolean after saving", async () => {
        const fixture = cluster("cluster0", ["single0"], "true");
        configure(fixture);
        const harness = ChargeModeHarness.create(component, edge);
        const control = harness.getForm().controls["surplusEssHasPriority"];
        control.setValue(false);
        control.markAsDirty();
        const update = spyOn(edge, "updateComponentConfig").and.callFake(async (_websocket, _id, properties) => {
            for (const { name, value } of properties) {
                fixture.properties[name] = value;
            }
            return success();
        });

        await harness.save(context);
        harness.refreshForm();

        expect(update).toHaveBeenCalledOnceWith(context.service.websocket, "cluster0", [
            { name: "surplusEssHasPriority", value: false },
        ]);
        expect(harness.getForm().value.surplusEssHasPriority).toBeFalse();
    });

    for (const [role, expected] of [
        [Role.GUEST, false],
        [Role.OWNER, true],
        [Role.INSTALLER, true],
        [Role.ADMIN, true],
    ] as const) {
        it(`checks permissions for ${role}`, () => {
            edge = DummyConfig.dummyEdge({ role });
            configure(cluster("cluster0", ["single0"], false));
            expect(view().lines.some((line) => line.type === "toggle-line")).toBe(expected);
        });
    }

    it("uses membership instead of the first cluster", async () => {
        configure(cluster("unrelated", ["other0"], false), cluster("matching", ["single0"], false));
        const harness = ChargeModeHarness.create(component, edge);
        const control = harness.getForm().controls["surplusEssHasPriority"];
        control.setValue(true);
        control.markAsDirty();
        const update = spyOn(edge, "updateComponentConfig").and.resolveTo();
        await harness.save(context);
        expect(update).toHaveBeenCalledOnceWith(context.service.websocket, "matching", [
            { name: "surplusEssHasPriority", value: true },
        ]);
    });

    for (const clusters of [
        [],
        [cluster("unrelated", ["other0"], false)],
        [cluster("disabled", ["single0"], false, false)],
        [cluster("first", ["single0"], false), cluster("second", ["single0"], false)],
    ]) {
        it("hides priority without an unambiguous active cluster", () => {
            configure(...clusters);
            expect(view().lines.some((line) => line.type === "toggle-line")).toBeFalse();
        });
    }

    it("ignores disabled clusters when resolving membership", () => {
        configure(cluster("disabled", ["single0"], false, false), cluster("active", ["single0"], false));
        expect(view().lines.some((line) => line.type === "toggle-line")).toBeTrue();
    });

    for (const ids of [["single0"], ["single0", "single1"]]) {
        it(`shows the shared-setting notice for ${ids.length} members`, () => {
            configure(cluster("cluster0", ids, false));
            expect(
                view().lines.some(
                    (line) =>
                        line.type === "info-line" &&
                        line.name === context.translate.instant("EVSE_SINGLE.SETTINGS.STORAGE_PRIORITY_SHARED"),
                ),
            ).toBe(ids.length > 1);
        });
    }

    for (const changed of [["mode"], ["surplusEssHasPriority"], ["mode", "surplusEssHasPriority"]]) {
        it(`saves only actual changes to ${changed.join(" and ")}`, async () => {
            configure(cluster("cluster0", ["single0"], false));
            const harness = ChargeModeHarness.create(component, edge);
            for (const name of changed) {
                const control = harness.getForm().controls[name];
                control.setValue(name === "mode" ? Mode.SURPLUS : true);
                control.markAsDirty();
            }
            const update = spyOn(edge, "updateComponentConfig").and.resolveTo();
            const toast = spyOn(context.service, "toast");
            await harness.save(context);
            expect(update.calls.allArgs().map((args) => [args[1], args[2]])).toEqual(
                changed.map((name) => [
                    name === "mode" ? "single0" : "cluster0",
                    [{ name, value: name === "mode" ? Mode.SURPLUS : true }],
                ]),
            );
            expect(harness.getForm().pristine).toBeTrue();
            expect(toast).toHaveBeenCalledWith(context.translate.instant("GENERAL.CHANGE_ACCEPTED"), "success");
        });
    }

    it("does not save a dirty control whose value was reverted", async () => {
        configure(cluster("cluster0", ["single0"], false));
        const harness = ChargeModeHarness.create(component, edge);
        harness.getForm().controls["surplusEssHasPriority"].markAsDirty();
        const update = spyOn(edge, "updateComponentConfig").and.resolveTo();
        await harness.save(context);
        expect(update).not.toHaveBeenCalled();
    });

    it("disables an enabled storage priority", async () => {
        configure(cluster("cluster0", ["single0"], true));
        const harness = ChargeModeHarness.create(component, edge);
        const control = harness.getForm().controls["surplusEssHasPriority"];
        control.setValue(false);
        control.markAsDirty();
        const update = spyOn(edge, "updateComponentConfig").and.resolveTo();
        await harness.save(context);
        expect(update).toHaveBeenCalledOnceWith(context.service.websocket, "cluster0", [
            { name: "surplusEssHasPriority", value: false },
        ]);
    });

    it("clears reverted controls when saving another changed setting", async () => {
        configure(cluster("cluster0", ["single0"], false));
        const harness = ChargeModeHarness.create(component, edge);
        const form = harness.getForm();
        form.controls["mode"].markAsDirty();
        form.controls["surplusEssHasPriority"].setValue(true);
        form.controls["surplusEssHasPriority"].markAsDirty();
        const update = spyOn(edge, "updateComponentConfig").and.resolveTo();
        await harness.save(context);
        expect(update).toHaveBeenCalledOnceWith(context.service.websocket, "cluster0", [
            { name: "surplusEssHasPriority", value: true },
        ]);
        expect(form.pristine).toBeTrue();
    });

    it("preserves pending changes through config notifications after a partial save", async () => {
        configure(cluster("cluster0", ["single0"], false));
        const harness = ChargeModeHarness.create(component, edge);
        const form = harness.getForm();
        form.controls["mode"].setValue(Mode.SURPLUS);
        form.controls["mode"].markAsDirty();
        form.controls["surplusEssHasPriority"].setValue(true);
        form.controls["surplusEssHasPriority"].markAsDirty();
        spyOn(edge, "updateComponentConfig").and.callFake(async (_websocket, id) => {
            if (id === "single0") {
                harness.refreshForm();
                return success();
            }
            throw new Error("Cluster update failed");
        });
        spyOn(context.service, "toast");
        await harness.save(context);
        expect(harness.getForm().controls["mode"].pristine).toBeTrue();
        expect(harness.getForm().controls["surplusEssHasPriority"].dirty).toBeTrue();
        expect(harness.getForm().value.surplusEssHasPriority).toBeTrue();
        expect(harness.getForm().dirty).toBeTrue();
    });

    for (const failedRequest of [1, 2]) {
        it(`reports failure of request ${failedRequest} without a complete success`, async () => {
            configure(cluster("cluster0", ["single0"], false));
            const harness = ChargeModeHarness.create(component, edge);
            const form = harness.getForm();
            form.controls["mode"].setValue(Mode.SURPLUS);
            form.controls["mode"].markAsDirty();
            form.controls["surplusEssHasPriority"].setValue(true);
            form.controls["surplusEssHasPriority"].markAsDirty();
            let requests = 0;
            spyOn(edge, "updateComponentConfig").and.callFake(async () => {
                if (++requests === failedRequest) {
                    throw new Error("Save failed");
                }
                return success();
            });
            const toast = spyOn(context.service, "toast");
            const stop = spyOn(context.service, "stopSpinner");
            await harness.save(context);
            expect(toast).toHaveBeenCalledOnceWith(jasmine.stringContaining("Save failed"), "danger");
            expect(form.controls["mode"].dirty).toBe(failedRequest === 1);
            expect(form.controls["surplusEssHasPriority"].dirty).toBeTrue();
            expect(stop).toHaveBeenCalledWith("formly-field-modal");
        });
    }
});
