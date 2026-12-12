import { PanelModel } from './model.js';
import { PanelPresenter } from './presenter.js';
import { PanelView } from './view.js';

new PanelPresenter(new PanelView(), new PanelModel()).iniciar();
