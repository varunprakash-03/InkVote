import api from './api';

const MAX_SIDE = 1000;

export const imageUrl = (id) => `${api.defaults.baseURL}/public/images/${id}`;

/** Shrinks the picture in the browser, which also turns sideways phone photos upright. Returns the new id. */
export const uploadImage = async (file) => {
    const bitmap = await createImageBitmap(file);
    const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.max(1, Math.round(bitmap.width * scale));
    canvas.height = Math.max(1, Math.round(bitmap.height * scale));
    canvas.getContext('2d').drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    const type = file.type === 'image/png' ? 'image/png' : 'image/jpeg'; // PNG keeps a transparent background
    const blob = await new Promise((resolve) => canvas.toBlob(resolve, type, 0.9));
    const form = new FormData();
    form.append('image', blob, 'image');
    const { data } = await api.post('/admin/images', form);
    return data.id;
};
