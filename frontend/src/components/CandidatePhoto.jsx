import { imageUrl } from '../services/images';
import './CandidateMedia.css';

/** The candidate's photo, or their initials when there is none. Decorative: the name is always next to it. */
export const CandidatePhoto = ({ candidate, className = '' }) => (
    candidate.photoId
        ? <img className={`candidate-photo ${className}`} src={imageUrl(candidate.photoId)} alt="" />
        : (
            <span className={`candidate-photo ${className}`} aria-hidden="true">
                {candidate.name.split(/\s+/).map((part) => part[0]).join('').slice(0, 2)}
            </span>
        )
);

/** The party's symbol picture with its name, whichever of the two exist. */
export const PartySymbol = ({ party, className = '' }) => (
    (party.symbolImageId || party.symbol) && (
        <span className={`party-symbol ${className}`}>
            {party.symbolImageId && <img src={imageUrl(party.symbolImageId)} alt={party.symbol ? '' : 'Party symbol'} />}
            {party.symbol}
        </span>
    )
);
