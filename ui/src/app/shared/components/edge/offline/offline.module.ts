import { NgModule } from "@angular/core";
import { BrowserModule } from "@angular/platform-browser";
import { IonicModule } from "@ionic/angular";
import { TranslatePipe } from "@ngx-translate/core";
import { OfflineComponent } from "./offline.component";

@NgModule({
    imports: [BrowserModule, IonicModule, TranslatePipe],
    declarations: [OfflineComponent],
    exports: [OfflineComponent],
})
export class EdgeOfflineModule {}
