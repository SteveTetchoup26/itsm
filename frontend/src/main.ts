import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { bootstrapApplication } from '@angular/platform-browser';
import { appConfig } from './app/app.config';
import { App } from './app/app';

// Dates and numbers written the French way (24/09/2026, 5 000).
registerLocaleData(localeFr);

bootstrapApplication(App, appConfig).catch((err) => console.error(err));
