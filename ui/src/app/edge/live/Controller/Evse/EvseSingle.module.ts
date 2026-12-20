import { NgOptimizedImage } from "@angular/common";
import { NgModule } from "@angular/core";
import { BrowserModule } from "@angular/platform-browser";
import { TranslateService } from "@ngx-translate/core";
import { AppModule } from "src/app/edge/settings/app/app.module";
import { UpdateAppComponent } from "src/app/edge/settings/app/update.component";
import { ModalModule } from "src/app/shared/components/modal/modal.module";
import { OeImageComponent } from "src/app/shared/components/oe-img/oe-img";
import { OneTasksComponent } from "src/app/shared/components/schedule/one-tasks/one-tasks";
import { ScheduleComponent } from "src/app/shared/components/schedule/schedule.component";
import { StatsComponent } from "src/app/shared/components/stats/stats";
import { PipeComponentsModule } from "src/app/shared/pipe/pipe.module";
import { SharedModule } from "src/app/shared/shared.module";
import { Language } from "src/app/shared/type/language";
import { FlatComponent } from "./flat/flat";
import { ChargeModeComponent } from "./pages/chargemode/chargemode";
import { EvseEnergyLimitComponent } from "./pages/energy-limit/energy-limit";
import { SchedulePowerChartComponent } from "./pages/forecast/chart/power.chart";
import { ScheduleChartComponent } from "./pages/forecast/chart/schedule.chart";
import { ModalComponent as EvseForecastPageComponent } from "./pages/forecast/forecast";
import { ChartComponent } from "./pages/history/chart/power.chart";
import { ChartComponent as StatusChartComponent } from "./pages/history/chart/status.chart";
import { ModalComponent as EvseHistoryPageComponent } from "./pages/history/history";
import { ModalComponent } from "./pages/home";
import { EvsePhaseSwitchingComponent } from "./pages/phase-switching/phase-switching";
import { EvseAddTaskComponent } from "./pages/schedule/task/add/add";
import { UpdateAppConfigComponent } from "./pages/update-app-config/update-app-config";
import cz from "./shared/i18n/cz.json";
import de from "./shared/i18n/de.json";
import en from "./shared/i18n/en.json";
import es from "./shared/i18n/es.json";
import fr from "./shared/i18n/fr.json";
import ja from "./shared/i18n/ja.json";
import lt from "./shared/i18n/lt.json";
import nl from "./shared/i18n/nl.json";
import sv from "./shared/i18n/sv.json";

@NgModule({
    imports: [
        BrowserModule,
        SharedModule,
        PipeComponentsModule,
        ModalModule,
        NgOptimizedImage,
        OeImageComponent,
        AppModule,
        UpdateAppComponent,
        ScheduleComponent,
        StatsComponent,
        EvseAddTaskComponent,
        OneTasksComponent,
        EvseHistoryPageComponent,
    ],
    declarations: [
        FlatComponent,
        ModalComponent,
        ChargeModeComponent,
        EvseForecastPageComponent,
        EvseEnergyLimitComponent,
        EvsePhaseSwitchingComponent,
        ScheduleChartComponent,
        SchedulePowerChartComponent,
        ChartComponent,
        StatusChartComponent,
        UpdateAppConfigComponent,
    ],
    exports: [FlatComponent, UpdateAppConfigComponent, UpdateAppComponent],
})
export class ControllerEvseSingle {
    constructor(private translate: TranslateService) {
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
    }
}
