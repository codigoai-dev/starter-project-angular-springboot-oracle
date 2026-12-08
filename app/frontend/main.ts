import { bootstrapApplication } from '@angular/platform-browser';
import { App, providers, type State } from './app';

const state: State = JSON.parse(document.getElementById('state')!.textContent!);
bootstrapApplication(App, { providers: providers(state) }).catch(error => console.error(error));
