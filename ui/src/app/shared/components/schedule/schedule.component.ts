import { DatePipe } from "@angular/common";
import { ChangeDetectionStrategy, ChangeDetectorRef, Component, ContentChild, effect, inject, Inject, Injector, input, Input, model, TemplateRef, } from "@angular/core";
import { FormBuilder, FormControl, FormGroup } from "@angular/forms";
import { ActivatedRoute } from "@angular/router";
import { ModalController } from "@ionic/angular";
import { TranslateService } from "@ngx-translate/core";
import { NgxSpinnerModule } from "ngx-spinner";
import { v4 as uuidv4 } from "uuid";

import { LiveDataService } from "src/app/edge/live/livedataservice";
import { AbstractModal } from "src/app/shared/components/modal/abstractModal";
import { PayloadFactory } from "src/app/shared/components/schedule/payload-factory";
import { DataService } from "src/app/shared/components/shared/dataservice";
import { WeekDayFormatter, WeekDayOption } from "src/app/shared/components/weekday-select/weekday-select";
import { EdgeConfig, Service, Websocket } from "src/app/shared/shared";
import { CommonUiModule } from "../../common-ui.module";
import { PipeComponentsModule } from "../../pipe/pipe.module";
import { RouteService } from "../../service/route/route.service";
import { Language } from "../../type/language";
import { ComponentsBaseModule } from "../components.module";
import { FlatWidgetButtonComponent } from "../flat/flat-widget-button/flat-widget-button";
import cz from "./i18n/cz.json";
import de from "./i18n/de.json";
import en from "./i18n/en.json";
import es from "./i18n/es.json";
import fr from "./i18n/fr.json";
import ja from "./i18n/ja.json";
import lt from "./i18n/lt.json";
import nl from "./i18n/nl.json";
import sv from "./i18n/sv.json";
import { JsCalendar } from "./js-calendar-task";
import { TimeOrDatePipe } from "./pipe/timeOrDay";
import { TaskService } from "./task-service";

export interface ScheduleVM {
    uid: string;
    start: string | null;
    end: string | null;
    durationText: string;
    recurrenceText: string;
    payloadText?: string;
    recurrenceRules: JsCalendar.Types.RecurrenceRule[];
}

@Component({
    selector: "oe-components-scheduler",
    templateUrl: "./schedule.component.html",
    imports: [
        TimeOrDatePipe,
        CommonUiModule,
        PipeComponentsModule,
        ComponentsBaseModule,
        FlatWidgetButtonComponent,
        NgxSpinnerModule,
    ],
    changeDetection: ChangeDetectionStrategy.Eager,
    providers: [{ provide: DataService, useClass: LiveDataService }, DatePipe],
})
export class ScheduleComponent extends AbstractModal {
    @ContentChild(TemplateRef) public content!: TemplateRef<unknown>;
    @Input({ required: true }) public payloadFactory!: PayloadFactory;
    public readonly componentId = input<string | null>(null);
    public readonly taskFilter = input<(task: JsCalendar.Task) => boolean>(() => true);

    public schedule = model<ScheduleVM[]>([]);
    protected spinnerId: string = uuidv4();
    protected canWrite: boolean = false;

    protected readonly taskService = inject(TaskService);
    private readonly routeService = inject(RouteService);
    private readonly injector = inject(Injector);

    constructor(
        @Inject(Websocket) protected override websocket: Websocket,
        @Inject(ActivatedRoute) protected override route: ActivatedRoute,
        @Inject(Service) protected override service: Service,
        @Inject(ModalController)
        public override modalController: ModalController,
        @Inject(TranslateService)
        protected override translate: TranslateService,
        @Inject(FormBuilder) public override formBuilder: FormBuilder,
        public override ref: ChangeDetectorRef,
    ) {
        super(websocket, route, service, modalController, translate, formBuilder, ref);

        Language.normalizeAdditionalTranslationFiles({
            cs: cz,
            de: de,
            en: en,
            es: es,
            fr: fr,
            ja: ja,
            lt: lt,
            nl: nl,
            sv: sv,
        }).then((translations) => {
            for (const { lang, translation, shouldMerge } of translations) {
                translate.setTranslation(lang, translation, shouldMerge);
            }
        });

        effect(() => {
            const edge = this.service.currentEdge();
            if (edge == null) {
                return;
            }

            const config = edge.getConfigSignal()();
            if (config == null || this.isInitialized == false || this.component == null) {
                return;
            }
            void this.updateComponent(config).then(() => this.onIsInitialized());
        });
    }

    public static translateRecurrence(
        recurrenceRule: JsCalendar.Types.RecurrenceRule[],
        translate: TranslateService,
    ): string {
        return recurrenceRule
            .map((el) => {
                switch (el.frequency) {
                    case "daily":
                        return translate.instant("JS_SCHEDULE.FREQ.DAILY");
                    case "weekly": {
                        const formatter = new WeekDayFormatter(
                            JsCalendar.WeekDays.getWeekDays(translate).map(
                                (x) => <WeekDayOption>{ key: x.key, displayName: x.displayName },
                            ),
                        );
                        const days = formatter.calculateDisplayTextForMultiple(el.byDay ?? []);
                        const weeklyLabel = translate.instant("JS_SCHEDULE.FREQ.WEEKLY");

                        return days ? `${weeklyLabel} (${days})` : weeklyLabel;
                    }
                    case "monthly":
                        return translate.instant("JS_SCHEDULE.FREQ.MONTHLY");
                    case "yearly":
                        return translate.instant("JS_SCHEDULE.FREQ.YEARLY");
                    default:
                        return;
                }
            })
            .join(",");
    }

    public override async updateComponent(config: EdgeConfig) {
        const componentId = this.componentId() ?? this.routeService.getRouteParam<string>("componentId");
        this.component = config.getComponentSafely(componentId);
    }

    public override onIsInitialized(): void {
        this.canWrite = this.payloadFactory.canWrite(this.edge);

        if (this.component?.id == null) {
            console.error("Can't load jscalendar tasks: Missing component id");
            return;
        }

        this.service.startSpinner(this.spinnerId);
        this.taskService
            .fetchTasks(this.component.id)
            .then((tasks) => {
                const newSchedule = tasks
                    .filter((el) => this.taskFilter()(el))
                    .map((item): ScheduleVM => {
                        const payload = this.payloadFactory.decodePayloadFromTask(item);

                        const start = JsCalendar.Utils.normalizeDateString(item.start);
                        return {
                            uid: item.uid ?? "",
                            start: payload == null || payload.hasStartDate() ? start : null,
                            end: JsCalendar.Utils.calculateEndTimeFromDuration(start, item?.duration ?? null),
                            durationText: "",
                            recurrenceText: this.parseRecurrence(item),
                            recurrenceRules: item.recurrenceRules ?? [],
                            payloadText: payload?.toPayloadText(this.injector) ?? undefined,
                        };
                    });
                this.canWrite = this.payloadFactory.canWrite(this.edge);
                this.schedule.set(newSchedule);
            })
            .catch((err: unknown) => {
                console.error("Error fetching schedule tasks:", err);
            })
            .finally(() => {
                this.service.stopSpinner(this.spinnerId);
            });
    }

    protected override getFormGroup(): FormGroup {
        return new FormGroup({
            task: new FormControl(null),
        });
    }
    private parseRecurrence(item: JsCalendar.Task): string {
        return ScheduleComponent.translateRecurrence(item.recurrenceRules ?? [], this.translate);
    }
}
