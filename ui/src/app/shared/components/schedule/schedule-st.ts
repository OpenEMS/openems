import { DatePipe } from "@angular/common";
import { Component, ChangeDetectionStrategy } from "@angular/core";
import { NgxSpinnerModule } from "ngx-spinner";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { CommonUiModule } from "../../common-ui.module";
import { PipeComponentsModule } from "../../pipe/pipe.module";
import { ComponentsBaseModule } from "../components.module";
import { FlatWidgetButtonComponent } from "../flat/flat-widget-button/flat-widget-button";
import { DataService } from "../shared/dataservice";
import { TimeOrDatePipe } from "./pipe/timeOrDay";
import { ScheduleComponent } from "./schedule.component";

@Component({
    selector: "oe-components-scheduler-single",
    templateUrl: "./schedule-st.html",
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
export class ScheduleSingleComponent extends ScheduleComponent {}
