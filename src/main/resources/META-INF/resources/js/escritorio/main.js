import { EscritorioModel } from './model.js';
import { EscritorioPresenter } from './presenter.js';
import { EscritorioView } from './view.js';

new EscritorioPresenter(new EscritorioView(), new EscritorioModel({ busqueda: location.search })).iniciar();
