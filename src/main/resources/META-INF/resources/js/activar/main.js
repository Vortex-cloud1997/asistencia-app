import { ActivarModel } from './model.js';
import { ActivarPresenter } from './presenter.js';
import { ActivarView } from './view.js';

// El token va después de «#»: el navegador no lo envía al servidor. Se quita de la barra de direcciones.
const token = location.hash.slice(1);
history.replaceState(null, '', location.pathname);

new ActivarPresenter(new ActivarView(), new ActivarModel(token)).iniciar();
