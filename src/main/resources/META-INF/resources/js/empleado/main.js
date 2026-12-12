import { EmpleadoModel } from './model.js';
import { EmpleadoPresenter } from './presenter.js';
import { iniciarPwa, revisarActualizacion } from './pwa.js';
import { EmpleadoView } from './view.js';

const pwa = { iniciar: iniciarPwa, revisar: revisarActualizacion };
const modelo = new EmpleadoModel({ busqueda: location.search });

new EmpleadoPresenter(new EmpleadoView(), modelo, pwa).iniciar();
