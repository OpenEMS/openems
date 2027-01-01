import { ChangeDetectionStrategy, Component, computed, inject, Input, OnChanges, OnDestroy, signal, SimpleChanges, } from "@angular/core";
import { FormBuilder, FormControl, FormGroup, ReactiveFormsModule } from "@angular/forms";
import { AlertController } from "@ionic/angular";
import { TranslateService } from "@ngx-translate/core";
import { NgxSpinnerModule } from "ngx-spinner";
import { Subscription } from "rxjs";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { ModalComponentsModule } from "src/app/shared/components/modal/modal.module";
import { OeCheckboxComponent } from "src/app/shared/components/oe-checkbox/oe-checkbox";
import { Converter } from "src/app/shared/components/shared/converter";
import { Edge, EdgeConfig, Service, Websocket } from "src/app/shared/shared";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { SohCycleState, SohDeterminationService } from "../../service/soh-determination.service";

type SohCycleControllerValue = Partial<SohCycleState> & {
    controllerId?: string;
    enabled?: boolean;
    logVerbosity?: string;
    isRunning?: boolean | null;
};

export type SohCycleSectionLayout = "modal" | "settings";
type SohCycleViewState = "loading" | "error" | "running" | "ready";
type SelectedSohCycleController = { formGroup: FormGroup; value: SohCycleControllerValue };

function isSameSelectedController(
    previous: SelectedSohCycleController | null,
    next: SelectedSohCycleController | null,
): boolean {
    if (previous == null || next == null) {
        return previous === next;
    }
    if (previous.formGroup !== next.formGroup) {
        return false;
    }
    const keys = new Set([...Object.keys(previous.value), ...Object.keys(next.value)]);
    return [...keys].every((key) =>
        Object.is(
            previous.value[key as keyof SohCycleControllerValue],
            next.value[key as keyof SohCycleControllerValue],
        ),
    );
}

@Component({
    selector: "soh-cycle-section",
    templateUrl: "./soh-cycle-section.html",
    styleUrl: "./soh-cycle-section.scss",
    changeDetection: ChangeDetectionStrategy.OnPush,
    standalone: true,
    imports: [
        CommonUiModule,
        ComponentsBaseModule,
        ModalComponentsModule,
        NgxSpinnerModule,
        OeCheckboxComponent,
        ReactiveFormsModule,
    ],
})
export class SohCycleSectionComponent implements OnChanges, OnDestroy {
    @Input({ required: true }) public component!: EdgeConfig.Component;
    @Input({ required: true }) public formGroup!: FormGroup;
    @Input({ required: true }) public spinnerId!: string;
    @Input({ required: true }) public edge!: Edge;
    @Input() public layout: SohCycleSectionLayout = "modal";

    public readonly Converter = Converter;

    protected pvOffFormGroup: FormGroup;

    protected readonly sohCycleViewState = computed<SohCycleViewState>(() => {
        if (this.isSohCycleLoading) {
            return "loading";
        }
        if (this.isSohCycleRunningWithError) {
            return "error";
        }
        if (this.isSohCycleRunning) {
            return "running";
        }
        return "ready";
    });

    private readonly essId = signal<string>("");
    /** Snapshot of this ESS's controller group; equality check suppresses updates caused by other ESS */
    private readonly selectedController = signal<SelectedSohCycleController | null>(null, {
        equal: isSameSelectedController,
    });
    private readonly sohDeterminationService = inject(SohDeterminationService);
    private readonly alertCtrl = inject(AlertController);
    private readonly translate = inject(TranslateService);
    private readonly service = inject(Service);
    private readonly websocket = inject(Websocket);
    private readonly formBuilder = inject(FormBuilder);
    private formGroupSubscription: Subscription | null = null;

    constructor() {
        this.pvOffFormGroup = this.formBuilder.group({
            pvOffConfirmed: new FormControl(false),
        });
    }

    public get isSohCycleLoading(): boolean {
        return this.sohCycleController?.isRunning === null;
    }

    public get isSohCycleRunningWithoutError(): boolean {
        return this.sohDeterminationService.getIsSohCycleRunningWithoutErrorSignal(this.essId())();
    }

    public get isSohCycleRunningWithError(): boolean {
        return this.sohDeterminationService.getIsSohCycleRunningWithErrorSignal(this.essId())();
    }

    public get isSohCycleRunning(): boolean {
        return this.sohDeterminationService.getIsSohCycleRunningSignal(this.essId())();
    }

    public get isSohCycleCapacityMeasured(): boolean {
        return this.sohDeterminationService.getIsSohCycleCapacityMeasuredSignal(this.essId())();
    }

    public get isSohCycleEnabled(): boolean {
        return this.sohCycleController?.enabled === true;
    }

    public get isDebugLogEnabled(): boolean {
        return this.sohCycleController?.logVerbosity === "DEBUG_LOG";
    }

    public get isPvOffConfirmed(): boolean {
        return this.pvOffFormGroup.get("pvOffConfirmed")?.value === true;
    }

    public get sohCycleControllerFormGroup(): FormGroup | null {
        return this.selectedController()?.formGroup ?? null;
    }

    public get sohCycleController(): SohCycleControllerValue | null {
        return this.selectedController()?.value ?? null;
    }

    private get sohCycleActionLabel(): string {
        if (this.isSohCycleCapacityMeasured) {
            return this.translate.instant("STORAGE.ADMIN_MODAL.BUTTONS.RESTART");
        }
        return this.translate.instant("STORAGE.ADMIN_MODAL.BUTTONS.START");
    }

    ngOnChanges(changes: SimpleChanges): void {
        if (changes["component"]) {
            this.essId.set(this.component?.id ?? "");
        }
        if (changes["formGroup"]) {
            this.formGroupSubscription?.unsubscribe();
            this.formGroupSubscription =
                this.formGroup?.valueChanges.subscribe(() => this.updateSelectedController()) ?? null;
        }
        if (changes["component"] || changes["formGroup"]) {
            this.updateSelectedController();
        }
    }

    ngOnDestroy(): void {
        this.formGroupSubscription?.unsubscribe();
        this.formGroupSubscription = null;
    }

    public async startSohCycle(): Promise<void> {
        if (this.edge == null || !this.isPvOffConfirmed) {
            return;
        }

        const isRunningControl = this.sohCycleControllerFormGroup?.get("isRunning") as FormControl | null;
        const controllerId = this.sohCycleController?.controllerId;

        if (isRunningControl == null || controllerId == null) {
            return;
        }

        const previousIsRunning = isRunningControl.value;
        isRunningControl.setValue(true);
        isRunningControl.markAsDirty();

        try {
            await this.edge.updateComponentConfig(this.websocket, controllerId, [{ name: "isRunning", value: true }]);
            isRunningControl.markAsPristine();
            this.pvOffFormGroup.get("pvOffConfirmed")?.setValue(false);
            this.service.toast(this.translate.instant("GENERAL.CHANGE_ACCEPTED"), "success");
        } catch (error) {
            isRunningControl.setValue(previousIsRunning);
            isRunningControl.markAsPristine();
            this.service.toast(this.translate.instant("GENERAL.CHANGE_FAILED") + "\n" + error, "danger");
        }
    }

    public async showRestartConfirmation(): Promise<void> {
        if (!this.isPvOffConfirmed) {
            return;
        }

        const alert = await this.alertCtrl.create({
            header: this.translate.instant("STORAGE.ADMIN_MODAL.SOH.RESTART_CONFIRMATION_TITLE"),
            message: this.translate.instant("STORAGE.ADMIN_MODAL.SOH.RESTART_WARNING"),
            buttons: [
                {
                    text: this.translate.instant("GENERAL.CANCEL"),
                    role: "cancel",
                },
                {
                    text: this.translate.instant("GENERAL.OK"),
                    handler: () => {
                        void this.startSohCycle();
                    },
                },
            ],
            cssClass: "alertController",
        });

        await alert.present();
    }

    protected startOrRestartSohCycle(): void {
        if (this.isSohCycleCapacityMeasured) {
            void this.showRestartConfirmation();
            return;
        }
        void this.startSohCycle();
    }

    protected setPvOffFormGroup(event: FormGroup): void {
        this.pvOffFormGroup = event;
    }

    private updateSelectedController(): void {
        const essGroup = FormUtils.findFormControlSafely(this.formGroup ?? null, this.component?.id ?? "");
        const controllerGroup =
            essGroup instanceof FormGroup ? FormUtils.findFormControlSafely(essGroup, "essSohCycleController") : null;
        if (!(controllerGroup instanceof FormGroup)) {
            this.selectedController.set(null);
            return;
        }
        this.selectedController.set({
            formGroup: controllerGroup,
            value: { ...(controllerGroup.value as SohCycleControllerValue) },
        });
    }
}
