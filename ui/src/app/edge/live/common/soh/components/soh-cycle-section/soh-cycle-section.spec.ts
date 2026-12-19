import { signal, WritableSignal } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { FormBuilder, FormControl, FormGroup } from "@angular/forms";
import { ActivatedRoute } from "@angular/router";
import { AlertController, IonicModule } from "@ionic/angular";
import { NgxSpinnerService } from "ngx-spinner";

import { BASE_TEST_BED } from "src/app/shared/components/shared/testing/utils.spec";
import { JsonrpcResponseSuccess } from "src/app/shared/jsonrpc/base";
import { Edge, EdgeConfig, Websocket } from "src/app/shared/shared";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { SohDeterminationService } from "../../service/soh-determination.service";
import { SohCycleSectionComponent } from "./soh-cycle-section";

function createControllerGroup(
    formBuilder: FormBuilder,
    values: {
        controllerId?: string;
        isRunning?: number | boolean | null;
        logVerbosity?: string;
        sohPercent?: number | null;
    } = {},
): FormGroup {
    return formBuilder.group({
        controllerId: new FormControl(values.controllerId ?? "ctrlEssSohCycle0"),
        enabled: new FormControl(true),
        isRunning: new FormControl<number | boolean | null>(values.isRunning === undefined ? false : values.isRunning),
        stateMachine: new FormControl(1),
        stateMachineDisplay: new FormControl("IDLE"),
        sohPercent: new FormControl<number | null>(values.sohPercent ?? null),
        logVerbosity: new FormControl(values.logVerbosity ?? "NONE"),
        measuredCapacity: new FormControl<number | null>(null),
        isBatteryBalanced: new FormControl(false),
        isMeasured: new FormControl(false),
    });
}

describe("SohCycleSectionComponent", () => {
    let fixture: ComponentFixture<SohCycleSectionComponent>;
    let component: SohCycleSectionComponent;
    let sohDeterminationServiceSpy: jasmine.SpyObj<SohDeterminationService>;
    let edgeSpy: jasmine.SpyObj<Edge>;
    let isRunning: WritableSignal<boolean>;
    let isRunningWithError: WritableSignal<boolean>;
    let isCapacityMeasured: WritableSignal<boolean>;

    beforeEach(async () => {
        isRunning = signal(false);
        isRunningWithError = signal(false);
        isCapacityMeasured = signal(false);
        sohDeterminationServiceSpy = jasmine.createSpyObj<SohDeterminationService>("SohDeterminationService", [
            "getIsSohCycleRunningSignal",
            "getIsSohCycleRunningWithoutErrorSignal",
            "getIsSohCycleRunningWithErrorSignal",
            "getIsSohCycleCapacityMeasuredSignal",
        ]);
        sohDeterminationServiceSpy.getIsSohCycleRunningSignal.and.returnValue(isRunning);
        sohDeterminationServiceSpy.getIsSohCycleRunningWithoutErrorSignal.and.returnValue(signal(false));
        sohDeterminationServiceSpy.getIsSohCycleRunningWithErrorSignal.and.returnValue(isRunningWithError);
        sohDeterminationServiceSpy.getIsSohCycleCapacityMeasuredSignal.and.returnValue(isCapacityMeasured);

        edgeSpy = jasmine.createSpyObj("Edge", ["updateComponentConfig"]);
        edgeSpy.updateComponentConfig.and.returnValue(Promise.resolve(new JsonrpcResponseSuccess("", {})));

        await TestBed.configureTestingModule({
            imports: [SohCycleSectionComponent, IonicModule.forRoot(), ...(BASE_TEST_BED.imports ?? [])],
            providers: [
                FormBuilder,
                { provide: Websocket, useValue: {} },
                { provide: ActivatedRoute, useValue: { snapshot: { params: {} } } },
                ...(BASE_TEST_BED.providers ?? []),
                { provide: SohDeterminationService, useValue: sohDeterminationServiceSpy },
                {
                    provide: AlertController,
                    useValue: jasmine.createSpyObj("AlertController", {
                        create: Promise.resolve({ present: () => Promise.resolve() }),
                    }),
                },
            ],
        }).compileComponents();

        fixture = TestBed.createComponent(SohCycleSectionComponent);
        component = fixture.componentInstance;

        const formBuilder = TestBed.inject(FormBuilder);
        const rootFormGroup = formBuilder.group({
            ctrlEssSohCycle0: formBuilder.group({ essSohCycleController: createControllerGroup(formBuilder) }),
        });

        fixture.componentRef.setInput("component", { id: "ctrlEssSohCycle0" } as EdgeConfig.Component);
        fixture.componentRef.setInput("formGroup", rootFormGroup);
        fixture.componentRef.setInput("spinnerId", "spinner-1");
        fixture.componentRef.setInput("edge", edgeSpy);

        fixture.detectChanges();
    });

    it("requires fresh PV-off confirmation for each accepted SoH run", async () => {
        await component.startSohCycle();
        expect(edgeSpy.updateComponentConfig).not.toHaveBeenCalled();

        component["pvOffFormGroup"].get("pvOffConfirmed")?.setValue(true);
        await component.startSohCycle();
        expect(edgeSpy.updateComponentConfig).toHaveBeenCalledTimes(1);
        expect(component.isPvOffConfirmed).toBe(false);

        isCapacityMeasured.set(true);
        const alertCtrl = TestBed.inject(AlertController) as jasmine.SpyObj<AlertController>;
        await component.showRestartConfirmation();
        expect(alertCtrl.create).not.toHaveBeenCalled();

        component["pvOffFormGroup"].get("pvOffConfirmed")?.setValue(true);
        await component.showRestartConfirmation();
        expect(alertCtrl.create).toHaveBeenCalledTimes(1);
        const buttons = alertCtrl.create.calls.mostRecent().args[0]?.buttons;
        if (!Array.isArray(buttons)) {
            fail("Expected restart confirmation buttons");
            return;
        }

        const restartButtonConfig = buttons.find((button) => typeof button !== "string" && button.role !== "cancel");
        expect(restartButtonConfig).toBeDefined();
        if (typeof restartButtonConfig === "string" || restartButtonConfig == null) {
            return;
        }
        restartButtonConfig.handler?.(undefined);
        await fixture.whenStable();
        expect(edgeSpy.updateComponentConfig).toHaveBeenCalledTimes(2);
        expect(component.isPvOffConfirmed).toBe(false);
        await component.showRestartConfirmation();
        expect(alertCtrl.create).toHaveBeenCalledTimes(1);
    });

    it("disables Start and Restart until PV-off is confirmed", () => {
        const nativeElement = fixture.nativeElement as HTMLElement;
        expect(nativeElement.textContent).toContain("STORAGE.ADMIN_MODAL.SOH.PV_OFF_CONFIRMATION");
        const startButton = nativeElement.querySelector("ion-item.soh-restart-action ion-button") as
            (HTMLElement & { disabled: boolean }) | null;
        expect(startButton?.disabled).toBe(true);

        isCapacityMeasured.set(true);
        fixture.detectChanges();
        const restartButton = nativeElement.querySelector("ion-item.soh-restart-action ion-button") as
            (HTMLElement & { disabled: boolean }) | null;
        expect(restartButton?.disabled).toBe(true);
    });

    it("seeds the selected controller immediately when inputs are replaced", () => {
        const formBuilder = TestBed.inject(FormBuilder);
        const previousRoot = component.formGroup;
        const essSohCycleController = createControllerGroup(formBuilder, { isRunning: null });
        const rootFormGroup = formBuilder.group({
            ess0: formBuilder.group({ essSohCycleController }),
        });

        fixture.componentRef.setInput("component", { id: "ess0" } as EdgeConfig.Component);
        fixture.componentRef.setInput("formGroup", rootFormGroup);
        fixture.detectChanges();

        const nativeElement = fixture.nativeElement as HTMLElement;
        expect(component.sohCycleControllerFormGroup).toBe(essSohCycleController);
        expect(nativeElement.querySelector(".soh-spinner-wrapper")).not.toBeNull();
        expect(nativeElement.querySelector(".soh-restart-block")).toBeNull();

        essSohCycleController.patchValue({ isRunning: 0 });
        fixture.detectChanges();

        expect(nativeElement.querySelector(".soh-spinner-wrapper")).toBeNull();
        expect(nativeElement.querySelector(".soh-restart-block")).not.toBeNull();

        FormUtils.findFormControlSafely(previousRoot, "isRunning")?.setValue(null);
        fixture.detectChanges();
        expect(component.sohCycleControllerFormGroup).toBe(essSohCycleController);
        expect(nativeElement.querySelector(".soh-spinner-wrapper")).toBeNull();
    });

    it("ignores value changes of other ESS sharing the same root form group", () => {
        const formBuilder = TestBed.inject(FormBuilder);
        const ess1Controller = createControllerGroup(formBuilder, { controllerId: "ctrlEssSohCycle1" });
        component.formGroup.addControl("ess1", formBuilder.group({ essSohCycleController: ess1Controller }));
        const selectedBefore = component["selectedController"]();
        AssertionUtils.assertIsDefined(selectedBefore);

        ess1Controller.patchValue({ isRunning: null, sohPercent: 80 });

        expect(component["selectedController"]()).toBe(selectedBefore);
        expect(component["sohCycleViewState"]()).toBe("ready");
    });

    for (const layout of ["modal", "settings"] as const) {
        it(`updates ${layout} controller values in place without manual change detection`, () => {
            fixture.componentRef.setInput("layout", layout);
            component.sohCycleControllerFormGroup?.patchValue({ logVerbosity: "DEBUG_LOG", sohPercent: 96 });
            fixture.detectChanges();

            const nativeElement = fixture.nativeElement as HTMLElement;
            expect(nativeElement.querySelector("pre")?.textContent).toContain('"sohPercent": 96');

            component.sohCycleControllerFormGroup?.patchValue({ sohPercent: 91 });
            fixture.detectChanges();

            expect(nativeElement.querySelector("pre")?.textContent).toContain('"sohPercent": 91');
        });
    }

    it("updates the modal view when the modal replaces its form group on new data", () => {
        const formBuilder = TestBed.inject(FormBuilder);
        const createRoot = (sohPercent: number) =>
            formBuilder.group({
                ctrlEssSohCycle0: formBuilder.group({
                    essSohCycleController: createControllerGroup(formBuilder, {
                        logVerbosity: "DEBUG_LOG",
                        sohPercent,
                    }),
                }),
            });

        fixture.componentRef.setInput("formGroup", createRoot(96));
        fixture.detectChanges();
        const nativeElement = fixture.nativeElement as HTMLElement;
        expect(nativeElement.querySelector("pre")?.textContent).toContain('"sohPercent": 96');

        const replacement = createRoot(91);
        fixture.componentRef.setInput("formGroup", replacement);
        fixture.detectChanges();

        expect(component.sohCycleControllerFormGroup).toBe(
            FormUtils.findFormControlSafely(replacement, "essSohCycleController") as FormGroup,
        );
        expect(nativeElement.querySelector("pre")?.textContent).toContain('"sohPercent": 91');
    });

    it("renders legacy modal layout by default and settings layout when layout is 'settings'", () => {
        const nativeElement = fixture.nativeElement as HTMLElement;
        expect(nativeElement.querySelector("ion-item-divider")).not.toBeNull();
        expect(nativeElement.querySelector(".soh-restart-block")).not.toBeNull();
        expect(nativeElement.querySelector("#soh-controller-section")).toBeNull();
        expect(nativeElement.querySelector("#restart-block")).toBeNull();
        expect(nativeElement.querySelector("oe-modal-info-line")).toBeNull();

        fixture.componentRef.setInput("layout", "settings");
        fixture.detectChanges();

        expect(nativeElement.querySelector("ion-item-divider")).toBeNull();
        expect(nativeElement.querySelector(".soh-restart-block")).toBeNull();
        const titleRow = nativeElement.querySelector("ion-row");
        const infoLine = nativeElement.querySelector("oe-modal-info-line");
        AssertionUtils.assertIsDefined(titleRow);
        AssertionUtils.assertIsDefined(infoLine);
        expect(titleRow.textContent).toContain("STORAGE.ADMIN_MODAL.SOH.TITLE");
        expect(titleRow.textContent).toContain("STORAGE.ADMIN_MODAL.SOH.TITLE_TIP");
        const title = titleRow.querySelector("ion-text.bold.ion-font-size-medium");
        AssertionUtils.assertIsDefined(title);
        expect(title.textContent).toContain("STORAGE.ADMIN_MODAL.SOH.TITLE");
        expect(titleRow.compareDocumentPosition(infoLine) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(nativeElement.querySelector("#soh-controller-section")).toBeNull();
        expect(nativeElement.querySelector("#restart-block")).toBeNull();

        const startButton = nativeElement.querySelector("ion-button") as (HTMLElement & { disabled: boolean }) | null;
        expect(startButton?.disabled).toBe(true);

        isRunning.set(true);
        fixture.detectChanges();
        expect(nativeElement.querySelector("oe-modal-card-line")).not.toBeNull();
        expect(nativeElement.querySelector("oe-checkbox")).toBeNull();
    });

    it("centers settings confirmation and action in separate rows", () => {
        fixture.componentRef.setInput("layout", "settings");
        fixture.detectChanges();

        const nativeElement = fixture.nativeElement as HTMLElement;
        const confirmation = nativeElement.querySelector("oe-checkbox");
        const action = nativeElement.querySelector("ion-button");
        const confirmationRow = confirmation?.parentElement?.closest("ion-row");
        const actionRow = action?.closest("ion-row");

        expect(confirmation).not.toBeNull();
        expect(action).not.toBeNull();
        expect(confirmationRow?.classList.contains("ion-justify-content-center")).toBe(true);
        expect(actionRow?.classList.contains("ion-justify-content-center")).toBe(true);
        expect(actionRow).not.toBe(confirmationRow);
        expect(confirmationRow?.nextElementSibling).toBe(actionRow);
        expect(confirmation?.closest("ion-col")?.getAttribute("size")).toBe("auto");
        expect(action?.closest("ion-col")?.getAttribute("size")).toBe("auto");
    });

    it("keeps settings Start gated by the shared PV checkbox", async () => {
        fixture.componentRef.setInput("layout", "settings");
        fixture.detectChanges();

        const nativeElement = fixture.nativeElement as HTMLElement;
        const action = nativeElement.querySelector("ion-button") as HTMLElement & { disabled: boolean };
        expect(action.disabled).toBe(true);

        const checkbox = nativeElement.querySelector("ion-checkbox") as HTMLIonCheckboxElement;
        checkbox.checked = true;
        checkbox.dispatchEvent(new CustomEvent("ionChange", { detail: { checked: true } }));
        fixture.detectChanges();

        expect(action.disabled).toBe(false);
        action.click();
        await fixture.whenStable();

        expect(edgeSpy.updateComponentConfig).toHaveBeenCalledOnceWith(TestBed.inject(Websocket), "ctrlEssSohCycle0", [
            { name: "isRunning", value: true },
        ]);
        expect(component.isPvOffConfirmed).toBe(false);
    });

    it("shows measured values and keeps settings Restart behind confirmation", async () => {
        isCapacityMeasured.set(true);
        fixture.componentRef.setInput("layout", "settings");
        fixture.detectChanges();

        const nativeElement = fixture.nativeElement as HTMLElement;
        const measurements = nativeElement.querySelectorAll("oe-modal-line");
        expect(measurements.length).toBe(2);
        const action = nativeElement.querySelector("ion-button") as HTMLIonButtonElement;
        expect(action.textContent).toContain("STORAGE.ADMIN_MODAL.BUTTONS.RESTART");
        expect(action.disabled).toBe(true);

        const checkbox = nativeElement.querySelector("ion-checkbox") as HTMLIonCheckboxElement;
        checkbox.checked = true;
        checkbox.dispatchEvent(new CustomEvent("ionChange", { detail: { checked: true } }));
        fixture.detectChanges();
        expect(action.disabled).toBe(false);

        action.click();
        await fixture.whenStable();

        const alertCtrl = TestBed.inject(AlertController) as jasmine.SpyObj<AlertController>;
        expect(alertCtrl.create).toHaveBeenCalledTimes(1);
        expect(edgeSpy.updateComponentConfig).not.toHaveBeenCalled();
    });

    it("shows the settings error card instead of confirmation and action", () => {
        isRunningWithError.set(true);
        fixture.componentRef.setInput("layout", "settings");
        fixture.detectChanges();

        const nativeElement = fixture.nativeElement as HTMLElement;
        expect(nativeElement.querySelector("oe-modal-card-line")?.textContent).toContain(
            "STORAGE.ADMIN_MODAL.SOH.ERROR",
        );
        expect(nativeElement.querySelector("oe-checkbox")).toBeNull();
        expect(nativeElement.querySelector("ion-button")).toBeNull();
    });

    for (const layout of ["modal", "settings"] as const) {
        it(`removes the named spinner overlay after ${layout} loading completes`, async () => {
            fixture.componentRef.setInput("layout", layout);
            fixture.componentRef.setInput("formGroup", component.formGroup);
            component.sohCycleControllerFormGroup?.patchValue({ isRunning: null });
            fixture.detectChanges();

            const spinnerService = TestBed.inject(NgxSpinnerService);
            await spinnerService.show(component.spinnerId, { type: "ball-clip-rotate-multiple", fullScreen: false });
            fixture.detectChanges();
            const nativeElement = fixture.nativeElement as HTMLElement;
            const overlay = nativeElement.querySelector(".ngx-spinner-overlay");
            expect(overlay).not.toBeNull();

            component.sohCycleControllerFormGroup?.patchValue({ isRunning: false });
            fixture.detectChanges();
            await fixture.whenStable();

            expect(nativeElement.querySelector("ngx-spinner")).toBeNull();
            expect(nativeElement.querySelector(".ngx-spinner-overlay")).toBeNull();
            expect(overlay?.isConnected).toBe(false);
            expect(nativeElement.querySelector("ion-button")).not.toBeNull();
        });
    }
});
