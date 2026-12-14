import { EmpleadoModel } from './model.js';
import { EmpleadoPresenter } from './presenter.js';
import {
  actualizarAlAbrir, buscarActualizacion, iniciarPwa, revisarActualizacion, versionLocal,
} from './pwa.js';
import { EmpleadoView } from './view.js';

const pwa = {
  iniciar: iniciarPwa,
  revisar: revisarActualizacion,
  versionLocal,
  buscarActualizacion,
};

// Si ya hay una versión nueva descargada, se aplica antes de mostrar nada (la página se recarga)
if (!(await actualizarAlAbrir())) {
  const modelo = new EmpleadoModel({ busqueda: location.search });
  new EmpleadoPresenter(new EmpleadoView(), modelo, pwa).iniciar();
}
