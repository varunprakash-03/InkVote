import { useState } from 'react';
import { errorMessage } from '../../../services/api';
import { imageUrl, uploadImage } from '../../../services/images';

/** Uploads as soon as a file is chosen. The value is the id of the stored image. */
const ImageField = ({ label, value, onChange }) => {
    const [status, setStatus] = useState('');

    const choose = async (e) => {
        const file = e.target.files[0];
        e.target.value = '';
        if (!file) return;
        setStatus('Uploading...');
        try {
            onChange(await uploadImage(file));
            setStatus('');
        } catch (err) {
            setStatus(err.response || err.request ? errorMessage(err) : 'This file is not a JPEG or PNG image.');
        }
    };

    return (
        <div className="image-field">
            {value && <img src={imageUrl(value)} alt="" />}
            <div>
                <label className="field">
                    {label}
                    <input type="file" accept="image/jpeg,image/png" onChange={choose} />
                </label>
                {status && <small role="status">{status}</small>}
                {value && <button type="button" className="link-button" onClick={() => onChange(null)}>Remove image</button>}
            </div>
        </div>
    );
};

export default ImageField;
