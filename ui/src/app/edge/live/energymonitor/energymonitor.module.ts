import { CommonModule } from "@angular/common";
import { NgModule } from "@angular/core";
import { BrowserModule } from "@angular/platform-browser";
import { BrowserAnimationsModule } from "@angular/platform-browser/animations";
import { NgxSpinnerModule } from "ngx-spinner";
import { SharedModule } from "src/app/shared/shared.module";
import { EnergymonitorChartComponent } from "./chart/chart.component";
import { ConsumptionSectionComponent } from "./chart/section/consumption.component";
import { GridSectionComponent } from "./chart/section/grid.component";
import { ProductionSectionComponent } from "./chart/section/production.component";
import { StorageSectionComponent } from "./chart/section/storage.component";
import { EnergymonitorComponent } from "./energymonitor.component";

@NgModule({
    imports: [CommonModule, NgxSpinnerModule],
    declarations: [
        EnergymonitorComponent,
        EnergymonitorChartComponent,
        ConsumptionSectionComponent,
        GridSectionComponent,
        ProductionSectionComponent,
        StorageSectionComponent,
    ],
    exports: [EnergymonitorComponent, EnergymonitorChartComponent],
})
export class EnergymonitorComponentModule {}

@NgModule({
    imports: [BrowserAnimationsModule, BrowserModule, SharedModule],
    exports: [EnergymonitorComponentModule],
})
export class EnergymonitorModule {}
