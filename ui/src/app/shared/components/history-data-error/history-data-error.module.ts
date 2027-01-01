import { CommonModule } from "@angular/common";
import { NgModule } from "@angular/core";
import { IonicModule } from "@ionic/angular";
import { TranslatePipe } from "@ngx-translate/core";
import { HistoryDataErrorComponent } from "./history-data-error.component";

@NgModule({
    imports: [CommonModule, IonicModule, TranslatePipe],
    declarations: [HistoryDataErrorComponent],
    exports: [HistoryDataErrorComponent],
})
export class HistoryDataErrorModule {}
