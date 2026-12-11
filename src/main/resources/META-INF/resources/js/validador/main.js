import { ValidadorModel } from './model.js';
import { ValidadorPresenter } from './presenter.js';
import { ValidadorView } from './view.js';

new ValidadorPresenter(new ValidadorView(), new ValidadorModel()).iniciar();
