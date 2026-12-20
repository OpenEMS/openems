import { signal } from "@angular/core";
import { FormGroup } from "@angular/forms";
import { TranslateService } from "@ngx-translate/core";
import { DummyConfig } from "src/app/shared/components/edge/edgeconfig.spec";
import { JsCalendar } from "src/app/shared/components/schedule/js-calendar-task";
import { Edge, EdgeConfig } from "src/app/shared/shared";
import { Role } from "src/app/shared/type/role";
import { CommonStorageManualControlComponent } from "./manual-control";
import { SharedEssOneShot } from "./shared";

describe("CommonStorageManualControlComponent", () => {
    const singleController = new EdgeConfig.Component(
        "ctrlEssSingle0",
        "Ess Single",
        true,
        false,
        "Ess.Controller.Single",
        { enabled: true, "ess.id": "ess0" },
    );
    const metaComponent = DummyConfig.Component.META();
    metaComponent.properties = { environmentStatus: "BETA_MANUAL" };
    const config = DummyConfig.from(
        metaComponent,
        DummyConfig.Component.ESS_CONTROLLER_SINGLE("ctrlEssSingle0", "Ess Single"),
    );

    let instance: CommonStorageManualControlComponent;
    let formGroup: FormGroup;
    let edge: Edge;
    let toastSpy: jasmine.Spy;
    let addTaskSpy: jasmine.Spy;
    let deleteTaskSpy: jasmine.Spy;
    let fetchTasksSpy: jasmine.Spy;
    let tasksSignal: ReturnType<typeof signal<JsCalendar.Task<Record<string, unknown>>[]>>;

    beforeEach(() => {
        instance = Object.create(CommonStorageManualControlComponent.prototype);
        formGroup = SharedEssOneShot.getFormGroup();
        edge = DummyConfig.dummyEdge({ role: Role.OWNER });
        spyOn(edge, "getCurrentConfig").and.returnValue(config);

        toastSpy = jasmine.createSpy("toast");
        addTaskSpy = jasmine.createSpy("addTask").and.resolveTo();
        deleteTaskSpy = jasmine.createSpy("deleteTask").and.resolveTo();
        fetchTasksSpy = jasmine.createSpy("fetchTasks").and.resolveTo();
        tasksSignal = signal<JsCalendar.Task<Record<string, unknown>>[]>([]);

        const translate = jasmine.createSpyObj<TranslateService>("TranslateService", ["instant"]);
        translate.instant.and.callFake((key: string) => key);

        Object.assign(instance, {
            form: () => formGroup,
            activeSingleController: signal<EdgeConfig.Component | null>(singleController),
            translationsReady: Promise.resolve(),
            isSubmitting: false,
            translate,
            navigationService: { navigateAbsoluteById: jasmine.createSpy("navigateAbsoluteById") },
            service: {
                currentEdge: () => edge,
                toast: toastSpy,
                startSpinner: jasmine.createSpy("startSpinner"),
                stopSpinner: jasmine.createSpy("stopSpinner"),
            },
            taskService: {
                fetchTasks: fetchTasksSpy,
                getTasks: () => tasksSignal,
                addTask: addTaskSpy,
                deleteTask: deleteTaskSpy,
            },
        });
    });

    it("rejects null or empty targetSoc without calling addTask", async () => {
        formGroup.patchValue({ targetSoc: null, manualPower: 3000 });
        await instance["startOneShot"]();
        expect(addTaskSpy).not.toHaveBeenCalled();
        expect(toastSpy).toHaveBeenCalledWith("GENERAL.CHANGE_FAILED", "danger");

        toastSpy.calls.reset();
        formGroup.patchValue({ targetSoc: "" as unknown as number });
        await instance["startOneShot"]();
        expect(addTaskSpy).not.toHaveBeenCalled();
        expect(toastSpy).toHaveBeenCalledWith("GENERAL.CHANGE_FAILED", "danger");
    });

    it("rejects non-positive manualPower without calling addTask", async () => {
        formGroup.patchValue({ targetSoc: 80, manualPower: 0 });
        await instance["startOneShot"]();
        expect(addTaskSpy).not.toHaveBeenCalled();
        expect(toastSpy).toHaveBeenCalledWith("GENERAL.CHANGE_FAILED", "danger");
    });

    it("blocks manual start when grid permission is disallowed", async () => {
        formGroup.patchValue({
            oneShotType: "MANUAL",
            manualDirection: "CHARGE",
            manualPower: 3000,
            targetSoc: 80,
            isEssChargeFromGridAllowed: false,
        });
        await instance["startOneShot"]();
        expect(addTaskSpy).not.toHaveBeenCalled();

        formGroup.patchValue({
            manualDirection: "DISCHARGE",
            isEssChargeFromGridAllowed: true,
            isEssDischargeToGridAllowed: false,
        });
        await instance["startOneShot"]();
        expect(addTaskSpy).not.toHaveBeenCalled();
    });

    it("replaces an existing active one-shot task on start", async () => {
        tasksSignal.set([
            {
                "@type": "Task",
                uid: "old-task-1",
                start: "2026-12-10T10:00:00",
                duration: "PT24H",
                recurrenceRules: [],
                "openems.io:payload": { class: "ManualOneShot", direction: "CHARGE", power: 2000, targetSoc: 70 },
            },
        ]);
        formGroup.patchValue({
            oneShotType: "MANUAL",
            manualDirection: "CHARGE",
            manualPower: 3500,
            targetSoc: 90,
            isEssChargeFromGridAllowed: true,
        });

        await instance["startOneShot"]();

        expect(deleteTaskSpy).toHaveBeenCalledWith("ctrlEssSingle0", "old-task-1");
        expect(addTaskSpy).toHaveBeenCalledWith(
            "ctrlEssSingle0",
            jasmine.objectContaining({
                "openems.io:payload": { class: "ManualOneShot", direction: "CHARGE", power: 3500, targetSoc: 90 },
            }),
        );
        expect(toastSpy).toHaveBeenCalledWith("GENERAL.CHANGE_ACCEPTED", "success");
    });

    it("cancels an active one-shot task", async () => {
        tasksSignal.set([
            {
                "@type": "Task",
                uid: "active-uid",
                start: "2026-12-10T10:00:00",
                duration: "PT24H",
                recurrenceRules: [],
                "openems.io:payload": { class: "ManualOneShot", direction: "DISCHARGE", power: 2000, targetSoc: 20 },
            },
        ]);

        await instance["cancelOneShot"]();

        expect(deleteTaskSpy).toHaveBeenCalledWith("ctrlEssSingle0", "active-uid");
        expect(toastSpy).toHaveBeenCalledWith("GENERAL.CHANGE_ACCEPTED", "success");
    });

    it("awaits fetchTasks in generateView and still renders if fetchTasks rejects", async () => {
        fetchTasksSpy.and.rejectWith(new Error("RPC timeout"));

        const view = await instance["generateView"]();

        expect(fetchTasksSpy).toHaveBeenCalledWith("ctrlEssSingle0");
        expect(view.title).toBe("STORAGE.FIX_ACTIVE_POWER.TITLE");
    });
});
